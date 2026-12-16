package co.edu.udea.casilda.service;

import co.edu.udea.casilda.dto.response.DerivacionInternaAlmaResponse;
import co.edu.udea.casilda.dto.response.DerivacionRecibidaResponse;
import co.edu.udea.casilda.exception.AtencionAlmaException;
import co.edu.udea.casilda.model.entity.DerivacionInternaAlma;
import co.edu.udea.casilda.repository.CatalogoAlmaItemRepository;
import co.edu.udea.casilda.repository.ConsultaContextoRemisionRepository;
import co.edu.udea.casilda.repository.DerivacionInternaAlmaRepository;
import co.edu.udea.casilda.repository.SeguimientoRemisionAlmaRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.core.Authentication;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
@RequiredArgsConstructor
@Slf4j
public class DerivacionInternaAlmaService {
    static final Set<String> SIN_DERIVACION = Set.of("SIN_DECISION", "NO_APLICA");
    private final AtencionAlmaService atencionService;
    private final ContextoRemisionAlmaService contextos;
    private final ConsultaContextoRemisionRepository referencias;
    private final DerivacionInternaAlmaRepository derivaciones;
    private final CatalogoAlmaItemRepository catalogos;
    private final SeguimientoRemisionAlmaRepository seguimientos;
    private final ValidacionSeguimientoRemisionAlma validacionSeguimiento;

    /** Coordinación del equipo de atención: quién ve lo que Línea Alma le deriva. */
    private static final Set<String> LECTURA_RECIBIDAS = Set.of("ADMIN", "COORDINADOR", "EA_COORDINACION");

    @Transactional(readOnly = true)
    public List<DerivacionRecibidaResponse> recibidasEquipoAtencion(Authentication auth) {
        atencionService.verificarRol(auth, LECTURA_RECIBIDAS);
        return derivaciones.findTop200ByDestinoOrderByFechaRegistroDesc("EA").stream()
                .map(DerivacionRecibidaResponse::desde).toList();
    }

    @Transactional
    public DerivacionInternaAlmaResponse crear(JsonNode request, Authentication auth) {
        atencionService.verificarRol(auth, RolesAlma.ESCRITURA_REMISIONES);
        ObjectNode datos = atencionService.comprobarObjeto(request, "", Set.of("tipoContexto", "idContexto",
                "destino", "motivo", "peligroInminente", "consentimiento", "perfilOrigen", "numeroControl"));
        for (String campo : List.of("tipoContexto", "idContexto", "destino", "motivo")) {
            atencionService.validarTipo(datos, campo, JsonNode::isTextual, "");
        }
        atencionService.validarTipo(datos, "peligroInminente", JsonNode::isBoolean, "");
        var contexto = contextos.resolver(
                datos.path("tipoContexto").asText(null), datos.path("idContexto").asText(null), auth, true);
        String destino = datos.path("destino").asText(null);
        if (!StringUtils.hasText(destino)
                || (catalogos.findByCatalogoAndCodigoAndActivoTrue("destinos-internos", destino).isEmpty()
                && catalogos.findByCatalogoAndCodigoAndActivoTrue("destinos-internos-aph", destino).isEmpty())) {
            throw atencionService.validacion(Map.of("destino", "Seleccione un destino activo."));
        }
        String motivo = datos.path("motivo").asText(null);
        boolean sinDerivacion = SIN_DERIVACION.contains(destino);
        if ((!sinDerivacion && !StringUtils.hasText(motivo))
                || (StringUtils.hasText(motivo) && (motivo.trim().length() < 5 || motivo.length() > 500))) {
            throw atencionService.validacion(Map.of("motivo", "Ingrese un motivo de 5 a 500 caracteres."));
        }
        boolean peligro = datos.path("peligroInminente").asBoolean(false);
        if (peligro && !"SPYB".equals(destino)) {
            throw atencionService.validacion(Map.of("peligroInminente", "La excepción solo aplica a SPyB."));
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
            // «No acepta» y «No aplica» son constancias: nunca chocan.
            enAmbito(contextos.ambito(contexto), contexto).stream()
                    .filter(d -> destino.equals(d.getDestino())
                            && !Set.of("CERRADA", "RECHAZADA").contains(d.getEstado()))
                    .findFirst().ifPresent(d -> {
                        throw contextos.remisionYaAbierta("DER-%04d".formatted(d.getId()), d.getPerfilOrigen());
                    });
        }
        DerivacionInternaAlma derivacion = new DerivacionInternaAlma();
        contexto.asociar(derivacion);
        derivacion.setAutor(origen.autor());
        derivacion.setPerfilOrigen(origen.perfil());
        derivacion.setNumeroControl(origen.numeroControl());
        derivacion.setDestino(destino);
        derivacion.setMotivo(StringUtils.hasText(motivo) ? motivo : null);
        derivacion.setPeligroInminente(peligro);
        derivacion.setConsentimiento(consentimiento == null || consentimiento.isNull() ? null : consentimiento.deepCopy());
        derivacion.setFechaRegistro(ahora);
        derivaciones.saveAndFlush(derivacion);
        contextos.registrarEvento(contexto, auth, "DERIVACION", ahora);
        log.info("Registrada derivación interna DER-{}", derivacion.getId());
        return DerivacionInternaAlmaResponse.desde(derivacion);
    }

    @Transactional(readOnly = true)
    public List<DerivacionInternaAlmaResponse> listar(String tipoContexto, String idContexto, Authentication auth) {
        atencionService.verificarRol(auth, RolesAlma.LECTURA_REMISIONES);
        var contexto = contextos.resolver(tipoContexto, idContexto, auth, false);
        var resultados = contexto.atencion() != null
                ? derivaciones.findByAtencionIdOrderByIdAsc(contexto.atencion().getId())
                : contexto.idCasoPsicologia() != null
                // Con contexto CASO se incluyen las remisiones de las atenciones vinculadas al caso.
                ? enAmbito(contextos.ambito(contexto), contexto)
                : derivaciones.findByCasoIdOrderByIdAsc(contexto.caso().getId());
        return resultados.stream()
                .map(DerivacionInternaAlmaResponse::desde).toList();
    }

    private List<DerivacionInternaAlma> enAmbito(ContextoRemisionAlmaService.Ambito ambito,
                                                  ContextoRemisionAlmaService.Contexto contexto) {
        if (ambito.idCasoPsicologia() == null && contexto.atencion() == null) {
            return derivaciones.findByCasoIdOrderByIdAsc(contexto.caso().getId());
        }
        List<DerivacionInternaAlma> todas = new java.util.ArrayList<>();
        if (ambito.idCasoPsicologia() != null) {
            todas.addAll(derivaciones.findByIdCasoPsicologiaOrderByIdAsc(ambito.idCasoPsicologia()));
        }
        if (!ambito.atenciones().isEmpty()) {
            todas.addAll(derivaciones.findByAtencionIdInOrderByIdAsc(ambito.atenciones()));
        }
        todas.sort(java.util.Comparator.comparing(DerivacionInternaAlma::getId));
        return todas;
    }

    @Transactional
    public DerivacionInternaAlmaResponse agregarSeguimiento(String codigo, JsonNode request, Authentication auth) {
        atencionService.verificarRol(auth, RolesAlma.ESCRITURA_REMISIONES);
        var contexto = contextoEditable(codigo, auth);
        DerivacionInternaAlma derivacion = derivacionEditable(codigo);
        Instant ahora = Instant.now();
        var seguimiento = validacionSeguimiento.crear(request, auth, ahora);
        seguimiento.setDerivacion(derivacion);
        derivacion.getSeguimientos().add(seguimiento);
        seguimientos.saveAndFlush(seguimiento);
        derivacion.setVersion(derivacion.getVersion() + 1);
        contextos.registrarEvento(contexto, auth, "ACTUALIZACION", ahora);
        log.info("Registrada novedad de derivación interna {}", codigo);
        return DerivacionInternaAlmaResponse.desde(derivacion);
    }

    @Transactional
    public DerivacionInternaAlmaResponse cerrar(String codigo, JsonNode request, Authentication auth) {
        atencionService.verificarRol(auth, RolesAlma.ESCRITURA_REMISIONES);
        ObjectNode datos = atencionService.comprobarObjeto(request, "", Set.of("version", "estado", "resultado"));
        var contexto = contextoEditable(codigo, auth);
        DerivacionInternaAlma derivacion = derivacionEditable(codigo);
        JsonNode version = datos.get("version");
        if (version == null || !version.isIntegralNumber() || !version.canConvertToInt()
                || version.intValue() != derivacion.getVersion()) {
            throw new AtencionAlmaException(HttpStatus.CONFLICT, "CONFLICTO_VERSION",
                    "La derivación cambió. Recargue antes de continuar.", Map.of("versionActual", derivacion.getVersion()));
        }
        atencionService.validarTipo(datos, "estado", JsonNode::isTextual, "");
        atencionService.validarTipo(datos, "resultado", JsonNode::isTextual, "");
        if (!"CERRADA".equals(datos.path("estado").asText(null))) {
            throw atencionService.validacion(Map.of("estado", "Seleccione el estado CERRADA."));
        }
        String resultado = datos.path("resultado").asText(null);
        if (!StringUtils.hasText(resultado) || resultado.trim().length() < 3 || resultado.length() > 500) {
            throw atencionService.validacion(Map.of("resultado", "Ingrese un resultado de 3 a 500 caracteres."));
        }
        Instant ahora = Instant.now();
        derivacion.setEstado("CERRADA");
        derivacion.setResultado(resultado.trim());
        derivacion.setFechaCierre(ahora);
        derivacion.setCerradoPor(atencionService.usuario(auth));
        derivacion.setVersion(derivacion.getVersion() + 1);
        contextos.registrarEvento(contexto, auth, "ACTUALIZACION", ahora);
        log.info("Cerrada derivación interna {}", codigo);
        return DerivacionInternaAlmaResponse.desde(derivacion);
    }

    private ContextoRemisionAlmaService.Contexto contextoEditable(String codigo, Authentication auth) {
        var referencia = referencias.buscarDerivacion(idDerivacion(codigo)).orElseThrow(this::noEncontrada);
        return contextos.resolver(referencia.tipo(), referencia.codigo(), auth, true);
    }

    private DerivacionInternaAlma derivacionEditable(String codigo) {
        DerivacionInternaAlma derivacion = derivaciones.findWithLockById(idDerivacion(codigo))
                .orElseThrow(this::noEncontrada);
        if ("CERRADA".equals(derivacion.getEstado()) || SIN_DERIVACION.contains(derivacion.getDestino())) {
            throw new AtencionAlmaException(HttpStatus.UNPROCESSABLE_ENTITY, "ATENCION_NO_EDITABLE",
                    "La derivación no admite modificaciones.", Map.of("estado", derivacion.getEstado()));
        }
        return derivacion;
    }

    private long idDerivacion(String codigo) {
        if (!codigo.matches("DER-\\d{4,19}")) {
            throw noEncontrada();
        }
        try {
            return Long.parseLong(codigo.substring(4));
        } catch (NumberFormatException ex) {
            throw noEncontrada();
        }
    }

    private AtencionAlmaException noEncontrada() {
        return new AtencionAlmaException(HttpStatus.NOT_FOUND, "DERIVACION_NO_ENCONTRADA",
                "No se encontró la derivación interna.", Map.of());
    }
}
