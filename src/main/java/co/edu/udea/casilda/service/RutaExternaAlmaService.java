package co.edu.udea.casilda.service;

import co.edu.udea.casilda.dto.response.RutaExternaAlmaResponse;
import co.edu.udea.casilda.exception.AtencionAlmaException;
import co.edu.udea.casilda.model.entity.RutaExternaAlma;
import co.edu.udea.casilda.repository.CatalogoAlmaItemRepository;
import co.edu.udea.casilda.repository.ConsultaContextoRemisionRepository;
import co.edu.udea.casilda.repository.RutaExternaAlmaRepository;
import co.edu.udea.casilda.repository.SeguimientoRemisionAlmaRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
@RequiredArgsConstructor
@Slf4j
public class RutaExternaAlmaService {
    private static final Set<String> ESTADOS = Set.of("ACTIVADA", "EN_SEGUIMIENTO", "CERRADA");
    private static final Set<String> RUTAS_PELIGRO_INMINENTE = Set.of(
            "LINEA_123_AGENCIA_MUJER", "LINEA_123_MUJER_ANTIOQUIA");
    private final AtencionAlmaService atencionService;
    private final ContextoRemisionAlmaService contextos;
    private final ConsultaContextoRemisionRepository referencias;
    private final RutaExternaAlmaRepository rutas;
    private final CatalogoAlmaItemRepository catalogos;
    private final SeguimientoRemisionAlmaRepository seguimientos;
    private final ValidacionSeguimientoRemisionAlma validacionSeguimiento;

    @Transactional
    public RutaExternaAlmaResponse crear(JsonNode request, Authentication auth) {
        atencionService.verificarRol(auth, RolesAlma.ESCRITURA_REMISIONES);
        ObjectNode datos = atencionService.comprobarObjeto(request, "", Set.of("tipoContexto", "idContexto",
                "entidad", "motivo", "fechaActivacion", "peligroInminente", "consentimiento",
                "entidadOtra", "perfilOrigen", "numeroControl"));
        for (String campo : List.of("tipoContexto", "idContexto", "entidad", "motivo", "fechaActivacion",
                "entidadOtra")) {
            atencionService.validarTipo(datos, campo, JsonNode::isTextual, "");
        }
        atencionService.validarTipo(datos, "peligroInminente", JsonNode::isBoolean, "");
        var contexto = contextos.resolver(datos.path("tipoContexto").asText(null),
                datos.path("idContexto").asText(null), auth, true);
        String entidad = datos.path("entidad").asText(null);
        boolean sinDerivacion = entidad != null && DerivacionInternaAlmaService.SIN_DERIVACION.contains(entidad);
        if (!StringUtils.hasText(entidad)
                || (catalogos.findByCatalogoAndCodigoAndActivoTrue("rutas-externas", entidad).isEmpty()
                && !(sinDerivacion && catalogos.findByCatalogoAndCodigoAndActivoTrue("destinos-internos", entidad).isPresent()))) {
            throw atencionService.validacion(Map.of("entidad", "Seleccione una entidad activa."));
        }
        // «entidadOtra» solo se admite con la entidad OTRA. Si viene, debe tener de 3 a 100 caracteres.
        String entidadOtra = datos.path("entidadOtra").asText(null);
        if ("OTRA".equals(entidad)) {
            if (datos.hasNonNull("entidadOtra")
                    && (entidadOtra.trim().length() < 3 || entidadOtra.trim().length() > 100)) {
                throw atencionService.validacion(Map.of("entidadOtra", "Indique cuál entidad, de 3 a 100 caracteres."));
            }
            entidadOtra = entidadOtra == null ? null : entidadOtra.trim();
        } else if (datos.hasNonNull("entidadOtra")) {
            throw atencionService.validacion(Map.of("entidadOtra", "Solo aplica cuando la entidad es «Otra»."));
        }
        String motivo = datos.path("motivo").asText(null);
        if ((!sinDerivacion && !StringUtils.hasText(motivo))
                || (StringUtils.hasText(motivo) && (motivo.trim().length() < 5 || motivo.length() > 500))) {
            throw atencionService.validacion(Map.of("motivo", "Ingrese un motivo de 5 a 500 caracteres."));
        }
        LocalDate fecha;
        try {
            fecha = LocalDate.parse(datos.path("fechaActivacion").asText(""));
        } catch (DateTimeParseException ex) {
            throw atencionService.validacion(Map.of("fechaActivacion", "Ingrese una fecha válida en formato AAAA-MM-DD."));
        }
        boolean peligro = datos.path("peligroInminente").asBoolean(false);
        if (peligro && !RUTAS_PELIGRO_INMINENTE.contains(entidad)) {
            throw atencionService.validacion(Map.of("peligroInminente", "La excepción solo aplica a Línea 123."));
        }
        Instant ahora = Instant.now();
        JsonNode consentimiento = datos.get("consentimiento");
        // APH no captura consentimiento informado: solo se exige en los demás contextos. Si viene, se valida.
        boolean contextoAph = "ATENCION_APH".equals(datos.path("tipoContexto").asText(null));
        if ((!contextoAph && !peligro && !sinDerivacion) || (consentimiento != null && !consentimiento.isNull())) {
            atencionService.validarConsentimiento(consentimiento, ahora, false);
        }
        var origen = contextos.origen(datos, contexto, auth);
        if (contextos.rechazarDuplicadas() && !sinDerivacion) {
            String otra = ContextoRemisionAlmaService.normalizar(entidadOtra);
            enAmbito(contextos.ambito(contexto), contexto).stream()
                    .filter(r -> entidad.equals(r.getEntidad()) && !"CERRADA".equals(r.getEstado())
                            && (!"OTRA".equals(entidad)
                            || otra.equals(ContextoRemisionAlmaService.normalizar(r.getEntidadOtra()))))
                    .findFirst().ifPresent(r -> {
                        throw contextos.remisionYaAbierta("RUT-%04d".formatted(r.getId()), r.getPerfilOrigen());
                    });
        }
        final String otraEntidad = entidadOtra;
        RutaExternaAlma ruta = new RutaExternaAlma();
        contexto.asociar(ruta);
        ruta.setAutor(origen.autor());
        ruta.setPerfilOrigen(origen.perfil());
        ruta.setNumeroControl(origen.numeroControl());
        ruta.setEntidadOtra(otraEntidad);
        ruta.setVersion(1);
        ruta.setEntidad(entidad);
        ruta.setMotivo(StringUtils.hasText(motivo) ? motivo : null);
        ruta.setFechaActivacion(fecha);
        ruta.setEstado(sinDerivacion ? "CERRADA" : "ACTIVADA");
        ruta.setPeligroInminente(peligro);
        ruta.setConsentimiento(consentimiento == null || consentimiento.isNull() ? null : consentimiento.deepCopy());
        ruta.setFechaRegistro(ahora);
        if (sinDerivacion) {
            ruta.setFechaCierre(ahora);
            ruta.setCerradoPor(atencionService.usuario(auth));
        }
        rutas.saveAndFlush(ruta);
        contextos.registrarEvento(contexto, auth, "DERIVACION", ahora);
        log.info("Creada ruta externa RUT-{}", ruta.getId());
        return RutaExternaAlmaResponse.desde(ruta);
    }

    @Transactional(readOnly = true)
    public List<RutaExternaAlmaResponse> listar(String tipoContexto, String idContexto, Authentication auth) {
        atencionService.verificarRol(auth, RolesAlma.LECTURA_REMISIONES);
        var contexto = contextos.resolver(tipoContexto, idContexto, auth, false);
        var resultados = contexto.atencion() != null
                ? rutas.findByAtencionIdOrderByIdAsc(contexto.atencion().getId())
                : contexto.idCasoPsicologia() != null
                // Con contexto CASO se incluyen las rutas de las atenciones vinculadas al caso.
                ? enAmbito(contextos.ambito(contexto), contexto)
                : rutas.findByCasoIdOrderByIdAsc(contexto.caso().getId());
        return resultados.stream().map(RutaExternaAlmaResponse::desde).toList();
    }

    private List<RutaExternaAlma> enAmbito(ContextoRemisionAlmaService.Ambito ambito,
                                            ContextoRemisionAlmaService.Contexto contexto) {
        if (ambito.idCasoPsicologia() == null && contexto.atencion() == null) {
            return rutas.findByCasoIdOrderByIdAsc(contexto.caso().getId());
        }
        List<RutaExternaAlma> todas = new java.util.ArrayList<>();
        if (ambito.idCasoPsicologia() != null) {
            todas.addAll(rutas.findByIdCasoPsicologiaOrderByIdAsc(ambito.idCasoPsicologia()));
        }
        if (!ambito.atenciones().isEmpty()) {
            todas.addAll(rutas.findByAtencionIdInOrderByIdAsc(ambito.atenciones()));
        }
        todas.sort(java.util.Comparator.comparing(RutaExternaAlma::getId));
        return todas;
    }

    @Transactional
    public RutaExternaAlmaResponse actualizar(String codigo, JsonNode request, Authentication auth) {
        atencionService.verificarRol(auth, RolesAlma.ESCRITURA_REMISIONES);
        ObjectNode datos = atencionService.comprobarObjeto(request, "", Set.of("version", "estado", "resultado"));
        long id = idRuta(codigo);
        var referencia = referencias.buscarRuta(id).orElseThrow(this::noEncontrada);
        var contexto = contextos.resolver(referencia.tipo(), referencia.codigo(), auth, true);
        RutaExternaAlma ruta = rutas.findWithLockById(id).orElseThrow(this::noEncontrada);
        JsonNode version = datos.get("version");
        if (version == null || !version.isIntegralNumber() || !version.canConvertToInt()
                || version.intValue() != ruta.getVersion()) {
            throw new AtencionAlmaException(HttpStatus.CONFLICT, "CONFLICTO_VERSION",
                    "La ruta cambió. Recargue antes de continuar.", Map.of("versionActual", ruta.getVersion()));
        }
        if ("CERRADA".equals(ruta.getEstado())) {
            throw new AtencionAlmaException(HttpStatus.UNPROCESSABLE_ENTITY, "ATENCION_NO_EDITABLE",
                    "La ruta cerrada no se puede modificar.", Map.of("estado", ruta.getEstado()));
        }
        atencionService.validarTipo(datos, "estado", JsonNode::isTextual, "");
        atencionService.validarTipo(datos, "resultado", JsonNode::isTextual, "");
        String estado = datos.path("estado").asText(null);
        if (estado == null || !ESTADOS.contains(estado)) {
            throw atencionService.validacion(Map.of("estado", "Seleccione un estado válido."));
        }
        String resultado = datos.path("resultado").asText(null);
        if (("CERRADA".equals(estado) && !StringUtils.hasText(resultado))
                || (resultado != null && (!StringUtils.hasText(resultado)
                || catalogos.findByCatalogoAndCodigoAndActivoTrue("resultados-ruta-externa", resultado).isEmpty()))) {
            throw atencionService.validacion(Map.of("resultado", "Seleccione un resultado válido."));
        }
        ruta.setEstado(estado);
        ruta.setResultado(resultado);
        Instant ahora = Instant.now();
        if ("CERRADA".equals(estado)) {
            ruta.setFechaCierre(ahora);
            ruta.setCerradoPor(atencionService.usuario(auth));
        }
        ruta.setVersion(ruta.getVersion() + 1);
        contextos.registrarEvento(contexto, auth, "ACTUALIZACION", ahora);
        log.info("Actualizada ruta externa {}", codigo);
        return RutaExternaAlmaResponse.desde(ruta);
    }

    @Transactional
    public RutaExternaAlmaResponse agregarSeguimiento(String codigo, JsonNode request, Authentication auth) {
        atencionService.verificarRol(auth, RolesAlma.ESCRITURA_REMISIONES);
        long id = idRuta(codigo);
        var referencia = referencias.buscarRuta(id).orElseThrow(this::noEncontrada);
        var contexto = contextos.resolver(referencia.tipo(), referencia.codigo(), auth, true);
        RutaExternaAlma ruta = rutas.findWithLockById(id).orElseThrow(this::noEncontrada);
        if ("CERRADA".equals(ruta.getEstado())) {
            throw new AtencionAlmaException(HttpStatus.UNPROCESSABLE_ENTITY, "ATENCION_NO_EDITABLE",
                    "La ruta cerrada no se puede modificar.", Map.of("estado", ruta.getEstado()));
        }
        Instant ahora = Instant.now();
        var seguimiento = validacionSeguimiento.crear(request, auth, ahora);
        seguimiento.setRuta(ruta);
        ruta.getSeguimientos().add(seguimiento);
        seguimientos.saveAndFlush(seguimiento);
        ruta.setVersion(ruta.getVersion() + 1);
        contextos.registrarEvento(contexto, auth, "ACTUALIZACION", ahora);
        log.info("Registrada novedad de ruta externa {}", codigo);
        return RutaExternaAlmaResponse.desde(ruta);
    }

    private long idRuta(String codigo) {
        if (!codigo.matches("RUT-\\d{4,19}")) {
            throw noEncontrada();
        }
        try {
            return Long.parseLong(codigo.substring(4));
        } catch (NumberFormatException ex) {
            throw noEncontrada();
        }
    }

    private AtencionAlmaException noEncontrada() {
        return new AtencionAlmaException(HttpStatus.NOT_FOUND, "RUTA_NO_ENCONTRADA",
                "No se encontró la ruta externa.", Map.of());
    }
}
