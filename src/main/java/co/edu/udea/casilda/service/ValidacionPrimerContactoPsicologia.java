package co.edu.udea.casilda.service;

import co.edu.udea.casilda.repository.CatalogoAlmaItemRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Valida el contenido del primer contacto antes de persistir información clínica. */
@Service
@RequiredArgsConstructor
public class ValidacionPrimerContactoPsicologia {
    private static final Set<String> CAMPOS = Set.of("version", "consentimiento", "persona",
            "valoracionRiesgo", "dimensiones", "presuntoAgresor", "acuerdos", "proximoControl", "vincularA",
            // Formulario Violeta (fase 3): el frontend solo los envía con su bandera encendida.
            "relacionadaConViolencias", "tipologiaViolencias", "contextoHechos", "evaluacion");
    private static final Set<String> CAMPOS_PERSONA = Set.of("primerNombre", "segundoNombre",
            "primerApellido", "segundoApellido", "fechaNacimiento", "identidadGenero", "vinculoUniversidad",
            "telefonoPrincipal", "correoPersonal", "correoInstitucional", "ciudad", "estrato");
    private final AtencionAlmaService atencionService;
    private final CatalogoAlmaItemRepository catalogos;
    private final ValidacionVioletaAlma violeta;

    /** «personaAmpliada» es la caracterización de Psicología ya fusionada con lo que había guardado. */
    public record Resultado(ObjectNode datos, ObjectNode persona, Instant proximoControl,
                            ObjectNode personaAmpliada) {}

    @Transactional(readOnly = true)
    public Resultado validar(JsonNode request, ObjectNode datosAtencion, Instant ahora) {
        ObjectNode datos = atencionService.comprobarObjeto(request, "", CAMPOS).deepCopy();
        atencionService.validarConsentimiento(datos.get("consentimiento"), ahora);

        ObjectNode atencion = datosAtencion.deepCopy();
        atencion.remove("psicologia");
        ObjectNode ampliada = ValidacionVioletaAlma.ampliadaGuardada(datosAtencion);
        ObjectNode cambiosAmpliada = null;
        JsonNode caracterizacion = datos.get("persona");
        if (caracterizacion != null && !caracterizacion.isNull()) {
            Set<String> permitidos = new java.util.HashSet<>(CAMPOS_PERSONA);
            permitidos.addAll(ValidacionVioletaAlma.PERSONA_AMPLIADA);
            ObjectNode persona = atencionService.comprobarObjeto(caracterizacion, "persona", permitidos).deepCopy();
            // Los campos ampliados son de Psicología: se guardan aparte y no entran a la persona de la atención.
            cambiosAmpliada = ValidacionVioletaAlma.separarAmpliada(persona);
            ObjectNode original = atencionService.comprobarObjeto(atencion.get("persona"), "persona",
                    AtencionAlmaService.CAMPOS_PERSONA);
            original.setAll(persona);
        }
        atencionService.validarTipos(atencion);
        atencionService.validarDatos(atencion, atencion.path("canalIngreso").asText().startsWith("REMISION_"));

        Map<String, String> errores = new LinkedHashMap<>();
        if (cambiosAmpliada != null) {
            violeta.validarAmpliada(cambiosAmpliada, ampliada,
                    atencion.path("persona").path("vinculoUniversidad").asText(null), "persona.", errores);
            ampliada.setAll(cambiosAmpliada);
        }
        JsonNode riesgo = datos.get("valoracionRiesgo");
        if (riesgo == null || riesgo.isNull()) {
            errores.put("valoracionRiesgo.nivel", "Indique el nivel de riesgo valorado.");
            errores.put("valoracionRiesgo.descripcion", "Describa la valoración.");
        } else {
            ObjectNode valoracion = atencionService.comprobarObjeto(riesgo, "valoracionRiesgo",
                    Set.of("nivel", "descripcion"));
            if (!valoracion.path("nivel").isTextual()
                    || !Set.of("ALTO", "MEDIO", "BAJO").contains(valoracion.path("nivel").asText())) {
                errores.put("valoracionRiesgo.nivel", "Seleccione un nivel de riesgo válido.");
            }
            validarTexto(valoracion.get("descripcion"), "valoracionRiesgo.descripcion", 10, 2000, errores);
        }
        validarTexto(datos.get("acuerdos"), "acuerdos", 10, 2000, errores);

        Instant proximo = null;
        JsonNode control = datos.get("proximoControl");
        if (control != null && control.isTextual()) {
            try {
                proximo = OffsetDateTime.parse(control.asText()).toInstant();
            } catch (DateTimeParseException ex) {
                errores.put("proximoControl", "Ingrese una fecha ISO-8601 con zona horaria.");
            }
        } else {
            errores.put("proximoControl", "Indique la fecha y hora del próximo control.");
        }
        if (proximo != null && !proximo.isAfter(ahora)) {
            errores.put("proximoControl", "El próximo control debe ser una fecha futura.");
        }

        JsonNode dimensiones = datos.get("dimensiones");
        if (dimensiones != null && !dimensiones.isNull()) {
            if (!dimensiones.isArray()) {
                errores.put("dimensiones", "Seleccione dimensiones válidas del catálogo.");
            } else {
                for (JsonNode dimension : dimensiones) {
                    if (!dimension.isTextual() || !activo("dimensiones-salud-mental", dimension.asText())) {
                        errores.put("dimensiones", "Seleccione dimensiones activas del catálogo.");
                        break;
                    }
                }
            }
        }

        boolean violencias = violeta.validarViolencias(datos, "", errores);
        JsonNode agresor = datos.get("presuntoAgresor");
        if (agresor != null && !agresor.isNull()) {
            // Se guarda siempre en cuatro campos de nombre, llegue como llegue.
            datos.set("presuntoAgresor", violeta.validarAgresor(agresor, violencias, "", errores));
        }
        violeta.validarEvaluacion(datos.get("evaluacion"), "", errores);
        atencionService.validarTipo(datos, "vincularA", JsonNode::isTextual, "");
        if (!errores.isEmpty()) {
            throw atencionService.validacion(errores);
        }
        return new Resultado(datos, ((ObjectNode) atencion.get("persona")).deepCopy(), proximo, ampliada);
    }

    private boolean activo(String catalogo, String codigo) {
        return catalogos.findByCatalogoAndCodigoAndActivoTrue(catalogo, codigo).isPresent();
    }

    private void validarTexto(JsonNode texto, String campo, int minimo, int maximo,
                              Map<String, String> errores) {
        if (texto == null || !texto.isTextual() || texto.asText().trim().length() < minimo
                || texto.asText().length() > maximo) {
            errores.put(campo, "Ingrese entre " + minimo + " y " + maximo + " caracteres.");
        }
    }
}
