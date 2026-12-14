package co.edu.udea.casilda.service;

import co.edu.udea.casilda.model.entity.CatalogoAlmaItem;
import co.edu.udea.casilda.repository.CatalogoAlmaItemRepository;
import co.edu.udea.casilda.repository.DiagnosticoAlmaRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

/**
 * Reglas de los bloques del Formulario Violeta (fase 3): caracterización ampliada, violencias,
 * presunto agresor y evaluación. Las comparten el primer contacto, la edición de la persona y el
 * registro de cada control. Son las mismas del servidor simulado del frontend
 * (casilda-frontend: linea-alma/mocks/violeta.validacion.ts).
 */
@Service
@RequiredArgsConstructor
public class ValidacionVioletaAlma {
    /** Campos de la persona que solo ve y escribe Psicología. Nunca vuelven en la atención que lee APH. */
    static final Set<String> PERSONA_AMPLIADA = Set.of("telefonoAdicional", "departamento", "municipio",
            "direccion", "barrio", "sexo", "orientacionSexual", "estadoCivil", "escolaridad", "regimenSalud",
            "eps", "sede", "unidadAcademica", "programa", "discapacidades", "discapacidadOtra");
    static final Set<String> CAMPOS_VIOLENCIAS = Set.of("relacionadaConViolencias", "tipologiaViolencias",
            "contextoHechos");
    private static final Map<String, String> CATALOGO_DE_PERSONA = Map.ofEntries(
            Map.entry("departamento", "departamentos"), Map.entry("municipio", "municipios"),
            Map.entry("sexo", "sexos"), Map.entry("orientacionSexual", "orientaciones-sexuales"),
            Map.entry("estadoCivil", "estados-civiles"), Map.entry("escolaridad", "escolaridades"),
            Map.entry("regimenSalud", "regimenes-salud"), Map.entry("eps", "eps"),
            Map.entry("sede", "sedes"), Map.entry("unidadAcademica", "unidades-academicas"),
            Map.entry("programa", "programas"));
    private static final Set<String> VINCULOS_SIN_UNIDAD = Set.of("EXTERNO", "SIN_VINCULO");
    private static final Set<String> NOMBRES_AGRESOR = Set.of("primerNombre", "segundoNombre",
            "primerApellido", "segundoApellido");
    private static final Set<String> CAMPOS_AGRESOR = Set.of("nombres", "apellidos", "primerNombre",
            "segundoNombre", "primerApellido", "segundoApellido", "vinculo", "convivencia", "observaciones",
            "vinculoOtro", "vinculoUdea");
    private static final Set<String> CAMPOS_CONTEXTO = Set.of("ambito", "lugar", "enActividadMisional",
            "actividadMisional");
    private static final Set<String> CAMPOS_EVALUACION = Set.of("antecedentes", "diagnosticoPrincipal",
            "tipoDiagnostico", "analisis");
    private static final Set<String> CAMPOS_REGISTRO = Set.of("persona", "valoracionRiesgo", "dimensiones",
            "presuntoAgresor", "relacionadaConViolencias", "tipologiaViolencias", "contextoHechos", "evaluacion");
    private static final Set<String> PERSONA_REGISTRO_BASE = Set.of("tipoIdentificacion",
            "numeroIdentificacion", "primerNombre", "segundoNombre", "primerApellido", "segundoApellido",
            "fechaNacimiento", "identidadGenero", "vinculoUniversidad", "telefonoPrincipal", "correoPersonal",
            "correoInstitucional", "ciudad", "estrato");
    private static final Pattern TELEFONO_ADICIONAL = Pattern.compile("^\\+?\\d{7,15}$");
    private static final String SIN_DISCAPACIDAD = "SIN_DISCAPACIDAD";
    private static final String SOLO_VIOLENCIAS = "Solo aplica si la atención está relacionada con violencias.";

    private final AtencionAlmaService atencionService;
    private final CatalogoAlmaItemRepository catalogos;
    private final DiagnosticoAlmaRepository diagnosticos;

    // ───────────────────────── persona ─────────────────────────

    /** Bloque de Psicología dentro de los datos de la atención; lo crea si falta. */
    static ObjectNode psicologia(ObjectNode datosAtencion) {
        JsonNode actual = datosAtencion.get("psicologia");
        return actual instanceof ObjectNode objeto ? objeto : datosAtencion.putObject("psicologia");
    }

    /** Caracterización ampliada guardada en la atención, o un objeto vacío. */
    static ObjectNode ampliadaGuardada(JsonNode datosAtencion) {
        JsonNode guardada = datosAtencion.path("psicologia").path("persona");
        return guardada instanceof ObjectNode objeto ? objeto.deepCopy()
                : com.fasterxml.jackson.databind.node.JsonNodeFactory.instance.objectNode();
    }

    /** Separa de «persona» los campos ampliados y los devuelve aparte. */
    static ObjectNode separarAmpliada(ObjectNode persona) {
        ObjectNode ampliada = persona.objectNode();
        for (String campo : PERSONA_AMPLIADA) {
            JsonNode valor = persona.remove(campo);
            if (valor != null) {
                ampliada.set(campo, valor);
            }
        }
        return ampliada;
    }

    /**
     * Valida los campos ampliados que llegan. «guardada» es lo ya registrado: sirve para comprobar
     * municipio contra departamento, o programa contra unidad, cuando solo llega uno de los dos.
     */
    void validarAmpliada(ObjectNode cambios, ObjectNode guardada, String vinculoUniversidad, String prefijo,
                         Map<String, String> errores) {
        if (cambios.isEmpty()) {
            return;
        }
        ObjectNode efectiva = guardada.deepCopy();
        efectiva.setAll(cambios);
        for (String campo : PERSONA_AMPLIADA) {
            JsonNode valor = cambios.get(campo);
            if (!campo.equals("discapacidades") && presente(valor) && !valor.isTextual()) {
                errores.put(prefijo + campo, "El valor debe ser texto.");
            }
        }
        String telefono = texto(cambios, "telefonoAdicional");
        if (telefono != null && !TELEFONO_ADICIONAL.matcher(telefono).matches()) {
            errores.put(prefijo + "telefonoAdicional", "Escriba solo números (de 7 a 15 dígitos).");
        }
        String direccion = texto(cambios, "direccion");
        if (direccion != null && direccion.length() > 150) {
            errores.put(prefijo + "direccion", "La dirección admite máximo 150 caracteres.");
        }
        String barrio = texto(cambios, "barrio");
        if (barrio != null && barrio.length() > 80) {
            errores.put(prefijo + "barrio", "El barrio admite máximo 80 caracteres.");
        }
        CATALOGO_DE_PERSONA.forEach((campo, catalogo) -> {
            String codigo = texto(cambios, campo);
            if (codigo != null && item(catalogo, codigo).isEmpty()) {
                errores.putIfAbsent(prefijo + campo, "El valor no existe en el catálogo.");
            }
        });
        validarPadre(cambios, efectiva, "municipio", "municipios", "departamento", prefijo,
                "El municipio no pertenece al departamento indicado.", errores);
        validarPadre(cambios, efectiva, "programa", "programas", "unidadAcademica", prefijo,
                "El programa no pertenece a la unidad académica indicada.", errores);
        if (vinculoUniversidad != null && VINCULOS_SIN_UNIDAD.contains(vinculoUniversidad)) {
            for (String campo : List.of("sede", "unidadAcademica", "programa")) {
                if (presente(cambios.get(campo))) {
                    errores.put(prefijo + campo, "No aplica para una persona sin vínculo con la Universidad.");
                }
            }
        }
        JsonNode marcadas = cambios.get("discapacidades");
        if (presente(marcadas)) {
            Set<String> vistas = new HashSet<>();
            boolean repetida = false;
            boolean desconocida = !marcadas.isArray();
            if (marcadas.isArray()) {
                for (JsonNode codigo : marcadas) {
                    if (!codigo.isTextual() || item("discapacidades", codigo.asText()).isEmpty()) {
                        desconocida = true;
                    } else if (!vistas.add(codigo.asText())) {
                        repetida = true;
                    }
                }
            }
            if (desconocida) {
                errores.put(prefijo + "discapacidades", "Hay una discapacidad que no existe en el catálogo.");
            } else if (repetida) {
                errores.put(prefijo + "discapacidades", "Hay una discapacidad repetida.");
            } else if (vistas.contains(SIN_DISCAPACIDAD) && vistas.size() > 1) {
                errores.put(prefijo + "discapacidades", "«No tiene discapacidad» no se combina con otras opciones.");
            }
        }
        if (cambios.has("discapacidades") || cambios.has("discapacidadOtra")) {
            boolean conOtra = false;
            JsonNode efectivas = efectiva.get("discapacidades");
            if (efectivas != null && efectivas.isArray()) {
                for (JsonNode codigo : efectivas) {
                    conOtra |= "OTRA".equals(codigo.asText());
                }
            }
            String otra = texto(efectiva, "discapacidadOtra");
            if (conOtra) {
                if (otra == null || otra.trim().length() < 3 || otra.trim().length() > 100) {
                    errores.putIfAbsent(prefijo + "discapacidadOtra",
                            "Indique cuál discapacidad (de 3 a 100 caracteres).");
                }
            } else if (presente(cambios.get("discapacidadOtra"))) {
                errores.putIfAbsent(prefijo + "discapacidadOtra",
                        "Solo aplica cuando entre las discapacidades está «Otra».");
            }
        }
    }

    private void validarPadre(ObjectNode cambios, ObjectNode efectiva, String campo, String catalogo,
                              String campoPadre, String prefijo, String mensaje, Map<String, String> errores) {
        if (!cambios.has(campo) && !cambios.has(campoPadre)) {
            return;
        }
        String codigo = texto(efectiva, campo);
        if (codigo == null) {
            return;
        }
        String padre = item(catalogo, codigo).map(CatalogoAlmaItem::getPadre).orElse(null);
        if (padre == null || !padre.equals(texto(efectiva, campoPadre))) {
            errores.putIfAbsent(prefijo + campo, mensaje);
        }
    }

    // ───────────────────────── presunto agresor ─────────────────────────

    /**
     * Valida el presunto agresor y lo devuelve como se guarda: siempre en cuatro campos de nombre.
     * Acepta los cuatro campos o «nombres» y «apellidos»; las dos formas juntas son un error.
     * «exigirCual» pide «vinculoOtro» cuando el vínculo es OTRO (solo con el bloque de violencias).
     */
    ObjectNode validarAgresor(JsonNode agresor, boolean exigirCual, String prefijo, Map<String, String> errores) {
        String ruta = prefijo + "presuntoAgresor";
        ObjectNode objeto = atencionService.comprobarObjeto(agresor, ruta, CAMPOS_AGRESOR).deepCopy();
        for (String campo : CAMPOS_AGRESOR) {
            if (campo.equals("convivencia")) {
                atencionService.validarTipo(objeto, campo, JsonNode::isBoolean, ruta + ".");
            } else {
                atencionService.validarTipo(objeto, campo, JsonNode::isTextual, ruta + ".");
            }
        }
        boolean unidos = objeto.hasNonNull("nombres") || objeto.hasNonNull("apellidos");
        boolean separados = NOMBRES_AGRESOR.stream().anyMatch(objeto::hasNonNull);
        if (unidos && separados) {
            errores.put(ruta, "Envíe los nombres en cuatro campos o en «nombres» y «apellidos», no en ambos.");
        }
        for (String campo : CAMPOS_AGRESOR) {
            if (campo.equals("convivencia") || campo.equals("vinculo") || campo.equals("vinculoUdea")
                    || campo.equals("vinculoOtro")) {
                continue;
            }
            int maximo = campo.equals("observaciones") ? 2000 : 100;
            String valor = texto(objeto, campo);
            if (valor != null && valor.length() > maximo) {
                errores.put(ruta + "." + campo, "Ingrese máximo " + maximo + " caracteres.");
            }
        }
        String vinculo = texto(objeto, "vinculo");
        if (StringUtils.hasText(vinculo) && item("vinculos-agresor", vinculo).isEmpty()) {
            errores.put(ruta + ".vinculo", "Seleccione un vínculo activo del catálogo.");
        }
        String otro = texto(objeto, "vinculoOtro");
        if ("OTRO".equals(vinculo)) {
            if ((exigirCual || otro != null)
                    && (otro == null || otro.trim().length() < 3 || otro.trim().length() > 100)) {
                errores.put(ruta + ".vinculoOtro", "Indique cuál es el vínculo (de 3 a 100 caracteres).");
            }
        } else if (otro != null) {
            errores.put(ruta + ".vinculoOtro", "Solo aplica cuando el vínculo es «Otro».");
        }
        String udea = texto(objeto, "vinculoUdea");
        if (udea != null && item("vinculos-agresor-udea", udea).isEmpty()) {
            errores.put(ruta + ".vinculoUdea", "El vínculo con la UdeA no existe en el catálogo.");
        }
        if (unidos && !separados) {
            partir(objeto, "nombres", "primerNombre", "segundoNombre");
            partir(objeto, "apellidos", "primerApellido", "segundoApellido");
        }
        objeto.remove("nombres");
        objeto.remove("apellidos");
        return objeto;
    }

    /** Primera palabra y resto: la misma regla con la que el frontend parte un nombre unido. */
    private static void partir(ObjectNode objeto, String unido, String primero, String segundo) {
        String valor = objeto.path(unido).asText("").trim();
        if (valor.isEmpty()) {
            return;
        }
        int corte = valor.indexOf(' ');
        objeto.put(primero, corte < 0 ? valor : valor.substring(0, corte));
        if (corte >= 0) {
            objeto.put(segundo, valor.substring(corte + 1).trim());
        }
    }

    /**
     * Deja el presunto agresor listo para leer: los cuatro campos y, además, «nombres» y «apellidos»
     * recompuestos, para la pantalla que todavía los usa.
     */
    static void completarAgresor(JsonNode agresor) {
        if (!(agresor instanceof ObjectNode objeto)) {
            return;
        }
        if (NOMBRES_AGRESOR.stream().noneMatch(objeto::hasNonNull)) {
            partir(objeto, "nombres", "primerNombre", "segundoNombre");
            partir(objeto, "apellidos", "primerApellido", "segundoApellido");
        }
        unir(objeto, "nombres", "primerNombre", "segundoNombre");
        unir(objeto, "apellidos", "primerApellido", "segundoApellido");
    }

    private static void unir(ObjectNode objeto, String unido, String primero, String segundo) {
        String valor = (objeto.path(primero).asText("") + " " + objeto.path(segundo).asText("")).trim();
        if (valor.isEmpty()) {
            objeto.putNull(unido);
        } else {
            objeto.put(unido, valor);
        }
    }

    // ───────────────────────── violencias ─────────────────────────

    /**
     * Valida el bloque de violencias de «datos» (primer contacto o registro de un control). Si no llega
     * ninguno de sus campos, el bloque no se usa y no se exige nada. Devuelve si el bloque está en uso.
     */
    boolean validarViolencias(ObjectNode datos, String prefijo, Map<String, String> errores) {
        if (CAMPOS_VIOLENCIAS.stream().noneMatch(datos::has)) {
            return false;
        }
        JsonNode relacionada = datos.get("relacionadaConViolencias");
        if (relacionada == null || !relacionada.isBoolean()) {
            errores.put(prefijo + "relacionadaConViolencias",
                    "Indique si la atención está relacionada con violencias.");
            return true;
        }
        JsonNode tipologia = datos.get("tipologiaViolencias");
        JsonNode contexto = datos.get("contextoHechos");
        if (!relacionada.booleanValue()) {
            if (tipologia != null && !tipologia.isNull() && !(tipologia.isArray() && tipologia.isEmpty())) {
                errores.put(prefijo + "tipologiaViolencias", SOLO_VIOLENCIAS);
            }
            if (presente(contexto)) {
                errores.put(prefijo + "contextoHechos", SOLO_VIOLENCIAS);
            }
            if (presente(datos.get("presuntoAgresor"))) {
                errores.put(prefijo + "presuntoAgresor", SOLO_VIOLENCIAS);
            }
            datos.putArray("tipologiaViolencias");
            datos.putNull("contextoHechos");
            return true;
        }
        if (tipologia == null || !tipologia.isArray() || tipologia.isEmpty()) {
            errores.put(prefijo + "tipologiaViolencias", "Marque al menos un tipo de violencia.");
        } else {
            String problema = problemaTipologia((ArrayNode) tipologia);
            if (problema != null) {
                errores.put(prefijo + "tipologiaViolencias", problema);
            }
        }
        if (presente(contexto)) {
            if (contexto.isObject()) {
                validarContexto((ObjectNode) contexto, prefijo + "contextoHechos", errores);
            } else {
                errores.put(prefijo + "contextoHechos", "El contexto de los hechos no tiene el formato esperado.");
            }
        } else {
            datos.putNull("contextoHechos");
        }
        return true;
    }

    private String problemaTipologia(ArrayNode tipologia) {
        Set<String> vistos = new HashSet<>();
        for (JsonNode entrada : tipologia) {
            if (!entrada.isObject() || !entrada.path("tipo").isTextual() || !entrada.path("subtipos").isArray()
                    || entrada.size() != 2) {
                return "La tipología de violencias no tiene el formato esperado.";
            }
            String tipo = entrada.path("tipo").asText();
            if (item("tipos-violencia", tipo).isEmpty()) {
                return "Hay un tipo de violencia que no existe en el catálogo.";
            }
            if (!vistos.add(tipo)) {
                return "Hay un tipo de violencia repetido.";
            }
            Set<String> subtipos = new HashSet<>();
            for (JsonNode subtipo : entrada.path("subtipos")) {
                if (!subtipo.isTextual() || !subtipos.add(subtipo.asText())) {
                    return "Hay un subtipo de violencia repetido.";
                }
                if (item("subtipos-violencia", subtipo.asText())
                        .filter(s -> tipo.equals(s.getPadre())).isEmpty()) {
                    return "Hay un subtipo que no pertenece al tipo de violencia marcado.";
                }
            }
            if (subtipos.contains("NO_APLICA") && subtipos.size() > 1) {
                return "«No aplica» no se puede combinar con otros subtipos.";
            }
        }
        return null;
    }

    private void validarContexto(ObjectNode contexto, String ruta, Map<String, String> errores) {
        atencionService.comprobarObjeto(contexto, ruta, CAMPOS_CONTEXTO);
        JsonNode ambito = contexto.get("ambito");
        if (presente(ambito) && (!ambito.isTextual() || item("ambitos-hecho", ambito.asText()).isEmpty())) {
            errores.put(ruta + ".ambito", "El ámbito no existe en el catálogo.");
        }
        JsonNode lugar = contexto.get("lugar");
        if (presente(lugar) && (!lugar.isTextual() || item("lugares-ocurrencia", lugar.asText()).isEmpty())) {
            errores.put(ruta + ".lugar", "El lugar no existe en el catálogo.");
        }
        JsonNode enActividad = contexto.get("enActividadMisional");
        if (presente(enActividad) && !enActividad.isBoolean()) {
            errores.put(ruta + ".enActividadMisional", "Indique sí o no.");
        }
        JsonNode actividad = contexto.get("actividadMisional");
        if (enActividad != null && enActividad.isBoolean() && enActividad.booleanValue()) {
            if (!presente(actividad) || !actividad.isTextual()
                    || item("actividades-misionales", actividad.asText()).isEmpty()) {
                errores.put(ruta + ".actividadMisional",
                        "Indique en cuál actividad misional ocurrieron los hechos.");
            }
        } else if (presente(actividad)) {
            errores.put(ruta + ".actividadMisional",
                    "Solo aplica si los hechos ocurrieron en una actividad misional.");
        }
    }

    // ───────────────────────── evaluación ─────────────────────────

    void validarEvaluacion(JsonNode evaluacion, String prefijo, Map<String, String> errores) {
        if (!presente(evaluacion)) {
            return;
        }
        String ruta = prefijo + "evaluacion";
        if (!evaluacion.isObject()) {
            errores.put(ruta, "La evaluación no tiene el formato esperado.");
            return;
        }
        ObjectNode objeto = atencionService.comprobarObjeto(evaluacion, ruta, CAMPOS_EVALUACION);
        for (String campo : List.of("antecedentes", "analisis")) {
            JsonNode valor = objeto.get(campo);
            if (presente(valor) && (!valor.isTextual() || valor.asText().trim().length() < 10
                    || valor.asText().trim().length() > 4000)) {
                errores.put(ruta + "." + campo, "Escriba entre 10 y 4000 caracteres.");
            }
        }
        JsonNode diagnostico = objeto.get("diagnosticoPrincipal");
        JsonNode tipo = objeto.get("tipoDiagnostico");
        if (presente(diagnostico)) {
            if (!diagnostico.isTextual() || diagnosticos.findByCodigoAndActivoTrue(diagnostico.asText()).isEmpty()) {
                errores.put(ruta + ".diagnosticoPrincipal", "El diagnóstico no existe en el catálogo CIE-10 vigente.");
            }
            if (!presente(tipo) || !tipo.isTextual() || item("tipos-diagnostico", tipo.asText()).isEmpty()) {
                errores.put(ruta + ".tipoDiagnostico", "Indique el tipo de diagnóstico.");
            }
        } else if (presente(tipo)) {
            errores.put(ruta + ".tipoDiagnostico", "Solo aplica cuando hay diagnóstico principal.");
        }
    }

    // ───────────────────────── registro de un control ─────────────────────────

    /**
     * Valida el «registro» de un control: la forma del primer contacto sin versión, consentimiento,
     * acuerdos, próximo control ni vinculación. Los errores salen con el prefijo «registro.».
     * Devuelve el registro como se guarda. «personaAtencion» y «ampliada» son lo vigente de la persona.
     */
    ObjectNode validarRegistro(JsonNode registro, JsonNode personaAtencion, ObjectNode ampliada,
                               Map<String, String> errores) {
        String prefijo = "registro.";
        ObjectNode datos = atencionService.comprobarObjeto(registro, "registro", CAMPOS_REGISTRO).deepCopy();
        JsonNode personaNodo = datos.get("persona");
        if (presente(personaNodo)) {
            Set<String> permitidos = new HashSet<>(PERSONA_REGISTRO_BASE);
            permitidos.addAll(PERSONA_AMPLIADA);
            ObjectNode persona = atencionService.comprobarObjeto(personaNodo, "registro.persona", permitidos)
                    .deepCopy();
            ObjectNode cambios = separarAmpliada(persona);
            String vinculo = persona.hasNonNull("vinculoUniversidad") ? persona.path("vinculoUniversidad").asText()
                    : personaAtencion == null ? null : personaAtencion.path("vinculoUniversidad").asText(null);
            validarAmpliada(cambios, ampliada, vinculo, "registro.persona.", errores);
        }
        JsonNode riesgo = datos.get("valoracionRiesgo");
        if (presente(riesgo)) {
            ObjectNode valoracion = atencionService.comprobarObjeto(riesgo, "registro.valoracionRiesgo",
                    Set.of("nivel", "descripcion"));
            if (!valoracion.path("nivel").isTextual()
                    || !Set.of("ALTO", "MEDIO", "BAJO").contains(valoracion.path("nivel").asText())) {
                errores.put("registro.valoracionRiesgo.nivel", "Seleccione un nivel de riesgo válido.");
            }
            JsonNode descripcion = valoracion.get("descripcion");
            if (presente(descripcion) && (!descripcion.isTextual() || descripcion.asText().trim().length() < 10
                    || descripcion.asText().length() > 2000)) {
                errores.put("registro.valoracionRiesgo.descripcion", "Ingrese entre 10 y 2000 caracteres.");
            }
        }
        JsonNode dimensiones = datos.get("dimensiones");
        if (presente(dimensiones)) {
            boolean validas = dimensiones.isArray();
            Set<String> vistas = new HashSet<>();
            if (validas) {
                for (JsonNode dimension : dimensiones) {
                    validas &= dimension.isTextual() && vistas.add(dimension.asText())
                            && item("dimensiones-salud-mental", dimension.asText()).isPresent();
                }
            }
            if (!validas) {
                errores.put("registro.dimensiones", "Seleccione dimensiones activas del catálogo, sin repetir.");
            }
        }
        boolean violencias = validarViolencias(datos, prefijo, errores);
        JsonNode agresor = datos.get("presuntoAgresor");
        if (presente(agresor)) {
            datos.set("presuntoAgresor", validarAgresor(agresor, violencias, prefijo, errores));
        }
        validarEvaluacion(datos.get("evaluacion"), prefijo, errores);
        return datos;
    }

    // ───────────────────────── lectura ─────────────────────────

    /** Completa un registro clínico para leerlo: nombres del agresor y nombre del diagnóstico. */
    void completarParaLeer(JsonNode registro) {
        if (!(registro instanceof ObjectNode objeto)) {
            return;
        }
        completarAgresor(objeto.get("presuntoAgresor"));
        String codigo = objeto.path("evaluacion").path("diagnosticoPrincipal").asText(null);
        if (StringUtils.hasText(codigo)) {
            objeto.put("diagnosticoPrincipalNombre",
                    diagnosticos.findById(codigo).map(d -> d.getNombre()).orElse(null));
        }
    }

    Map<String, String> nuevosErrores() {
        return new LinkedHashMap<>();
    }

    private Optional<CatalogoAlmaItem> item(String catalogo, String codigo) {
        return catalogos.findByCatalogoAndCodigoAndActivoTrue(catalogo, codigo);
    }

    static boolean presente(JsonNode valor) {
        return valor != null && !valor.isNull() && !(valor.isTextual() && valor.asText().isEmpty());
    }

    /** Texto presente de un campo, o null si falta, es nulo, está vacío o no es texto. */
    private static String texto(JsonNode objeto, String campo) {
        JsonNode valor = objeto.get(campo);
        return presente(valor) && valor.isTextual() ? valor.asText() : null;
    }
}
