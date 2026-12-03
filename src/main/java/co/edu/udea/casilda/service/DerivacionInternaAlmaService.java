package co.edu.udea.casilda.service;

import co.edu.udea.casilda.dto.response.DerivacionInternaAlmaResponse;
import co.edu.udea.casilda.exception.AtencionAlmaException;
import co.edu.udea.casilda.model.entity.AtencionAlmaAph;
import co.edu.udea.casilda.model.entity.DerivacionInternaAlma;
import co.edu.udea.casilda.repository.CatalogoAlmaItemRepository;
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
    private static final Set<String> ROLES = Set.of("TECNICO_APH", "ADMIN");
    static final Set<String> SIN_DERIVACION = Set.of("SIN_DECISION", "NO_APLICA");
    private final AtencionAlmaService atencionService;
    private final DerivacionInternaAlmaRepository derivaciones;
    private final CatalogoAlmaItemRepository catalogos;
    private final SeguimientoRemisionAlmaRepository seguimientos;
    private final ValidacionSeguimientoRemisionAlma validacionSeguimiento;

    @Transactional
    public DerivacionInternaAlmaResponse crear(JsonNode request, Authentication auth) {
        atencionService.verificarRol(auth, ROLES);
        ObjectNode datos = atencionService.comprobarObjeto(request, "", Set.of("tipoContexto", "idContexto",
                "destino", "motivo", "peligroInminente", "consentimiento"));
        for (String campo : List.of("tipoContexto", "idContexto", "destino", "motivo")) {
            atencionService.validarTipo(datos, campo, JsonNode::isTextual, "");
        }
        atencionService.validarTipo(datos, "peligroInminente", JsonNode::isBoolean, "");
        AtencionAlmaAph atencion = atencionService.contextoAphPropietario(
                datos.path("tipoContexto").asText(null), datos.path("idContexto").asText(null), auth, true);
        atencionService.verificarAbiertaParaRutas(atencion);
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
        if ((!peligro && !sinDerivacion) || (consentimiento != null && !consentimiento.isNull())) {
            atencionService.validarConsentimiento(consentimiento, ahora, false);
        }
        DerivacionInternaAlma derivacion = new DerivacionInternaAlma();
        derivacion.setAtencion(atencion);
        derivacion.setDestino(destino);
        derivacion.setMotivo(StringUtils.hasText(motivo) ? motivo : null);
        derivacion.setPeligroInminente(peligro);
        derivacion.setConsentimiento(consentimiento == null || consentimiento.isNull() ? null : consentimiento.deepCopy());
        derivacion.setFechaRegistro(ahora);
        derivaciones.saveAndFlush(derivacion);
        atencionService.registrarEvento(atencion, atencionService.usuario(auth), "DERIVACION", ahora);
        log.info("Registrada derivación interna DER-{} para atención {}", derivacion.getId(), atencion.getCodigo());
        return DerivacionInternaAlmaResponse.desde(derivacion);
    }

    @Transactional(readOnly = true)
    public List<DerivacionInternaAlmaResponse> listar(String tipoContexto, String idContexto, Authentication auth) {
        atencionService.verificarRol(auth, ROLES);
        AtencionAlmaAph atencion = atencionService.contextoAphPropietario(tipoContexto, idContexto, auth, false);
        return derivaciones.findByAtencionIdOrderByIdAsc(atencion.getId()).stream()
                .map(DerivacionInternaAlmaResponse::desde).toList();
    }

    @Transactional
    public DerivacionInternaAlmaResponse agregarSeguimiento(String codigo, JsonNode request, Authentication auth) {
        atencionService.verificarRol(auth, ROLES);
        DerivacionInternaAlma derivacion = derivacionEditable(codigo, auth);
        Instant ahora = Instant.now();
        var seguimiento = validacionSeguimiento.crear(request, auth, ahora);
        seguimiento.setDerivacion(derivacion);
        derivacion.getSeguimientos().add(seguimiento);
        seguimientos.saveAndFlush(seguimiento);
        derivacion.setVersion(derivacion.getVersion() + 1);
        atencionService.registrarEvento(derivacion.getAtencion(), seguimiento.getAutor(), "ACTUALIZACION", ahora);
        log.info("Registrada novedad de derivación interna {}", codigo);
        return DerivacionInternaAlmaResponse.desde(derivacion);
    }

    @Transactional
    public DerivacionInternaAlmaResponse cerrar(String codigo, JsonNode request, Authentication auth) {
        atencionService.verificarRol(auth, ROLES);
        ObjectNode datos = atencionService.comprobarObjeto(request, "", Set.of("version", "estado", "resultado"));
        DerivacionInternaAlma derivacion = derivacionEditable(codigo, auth);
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
        derivacion.setEstado("CERRADA");
        derivacion.setResultado(resultado.trim());
        derivacion.setVersion(derivacion.getVersion() + 1);
        atencionService.registrarEvento(derivacion.getAtencion(), atencionService.usuario(auth), "ACTUALIZACION", Instant.now());
        log.info("Cerrada derivación interna {}", codigo);
        return DerivacionInternaAlmaResponse.desde(derivacion);
    }

    private DerivacionInternaAlma derivacionEditable(String codigo, Authentication auth) {
        long id = idDerivacion(codigo);
        String atencion = derivaciones.findCodigoAtencionById(id).orElseThrow(this::noEncontrada);
        atencionService.verificarAbiertaParaRutas(atencionService.contextoAphPropietario("ATENCION_APH", atencion, auth, true));
        DerivacionInternaAlma derivacion = derivaciones.findByIdForUpdate(id).orElseThrow(this::noEncontrada);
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
