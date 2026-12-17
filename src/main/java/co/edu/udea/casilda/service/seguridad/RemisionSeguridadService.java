package co.edu.udea.casilda.service.seguridad;

import co.edu.udea.casilda.dto.request.seguridad.CrearRemisionSeguridadRequest;
import co.edu.udea.casilda.dto.request.seguridad.RadicadoUadRequest;
import co.edu.udea.casilda.dto.request.seguridad.RegistrarRequerimientoUadRequest;
import co.edu.udea.casilda.dto.response.seguridad.RemisionRecibidaResponse;
import co.edu.udea.casilda.dto.response.seguridad.RemisionSeguridadResponse;
import co.edu.udea.casilda.dto.response.seguridad.RequerimientoUadResponse;
import co.edu.udea.casilda.exception.AccesoDenegadoException;
import co.edu.udea.casilda.exception.ConflictoEstadoException;
import co.edu.udea.casilda.exception.FieldValidationException;
import co.edu.udea.casilda.exception.ResourceNotFoundException;
import co.edu.udea.casilda.model.entity.seguridad.PersonaRegistroSeguridad;
import co.edu.udea.casilda.model.entity.seguridad.RegistroSeguridad;
import co.edu.udea.casilda.model.entity.seguridad.RemisionSeguridad;
import co.edu.udea.casilda.model.entity.seguridad.RequerimientoUadSeguridad;
import co.edu.udea.casilda.model.enums.seguridad.*;
import co.edu.udea.casilda.repository.seguridad.RemisionSeguridadRepository;
import co.edu.udea.casilda.repository.seguridad.RequerimientoUadSeguridadRepository;
import co.edu.udea.casilda.service.uad.UadMapeoVinculacion;
import co.edu.udea.casilda.service.uad.UadRadicacionService;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Remisiones de Seguridad. Cada destino interno recibe algo: la UAD una noticia; Línea Alma y Equipo de
 * Atención la ven en su bandeja de recibidas. Los externos solo quedan registrados.
 */
@Service
@RequiredArgsConstructor
public class RemisionSeguridadService {

    private final RemisionSeguridadRepository remisiones;
    private final RequerimientoUadSeguridadRepository requerimientos;
    private final RegistroSeguridadService registros;
    private final SeguridadUsuarioActual usuarioActual;
    private final HistorialSeguridadService historial;
    private final ApplicationEventPublisher eventos;

    @Transactional
    public RemisionSeguridadResponse crear(final CrearRemisionSeguridadRequest req) {
        final SeguridadUsuarioActual.Actor actor = usuarioActual.actual();
        final ErroresCampo errores = new ErroresCampo();
        final DestinoRemisionSeguridad destino =
                errores.codigo(DestinoRemisionSeguridad.class, req.getDestino(), "destino", true);
        errores.lanzarSiHay();
        if (actor.perfil() == PerfilSeguridad.COORDINACION
                || (actor.perfil() == PerfilSeguridad.CENTRAL && destino != DestinoRemisionSeguridad.LINEA_ALMA)) {
            throw new AccesoDenegadoException("Su rol no puede remitir a ese destino.");
        }
        final RegistroSeguridad registro = registros.visible(req.getIdRegistroSeguridad(), actor);
        final boolean rutaVioleta = destino == DestinoRemisionSeguridad.LINEA_ALMA
                || destino == DestinoRemisionSeguridad.EQUIPO_ATENCION;
        if (rutaVioleta && !registro.getConsentimiento().isAutorizaActivacionRuta()) {
            throw new FieldValidationException(Map.of("destino",
                    "La persona no autorizó activar la Ruta Violeta en esta actuación."));
        }
        if (destino.esExterno() && !StringUtils.hasText(req.getEntidadExterna())) {
            throw new FieldValidationException(Map.of("entidadExterna", "Indique la entidad."));
        }
        if (!destino.esExterno()) {
            remisiones.bloquearActuacion(registro.getId());
        }
        if (!destino.esExterno() && remisiones.existsByRegistroIdAndDestino(registro.getId(), destino)) {
            throw new ConflictoEstadoException("Esta actuación ya fue remitida a " + destino.getNombre() + ".");
        }

        final RemisionSeguridad remision = new RemisionSeguridad();
        remision.setRegistro(registro);
        remision.setDestino(destino);
        remision.setMotivo(req.getMotivo().trim());
        remision.setFechaRemision(Instant.now());
        remision.setUsuarioRemitente(actor.email());
        if (destino == DestinoRemisionSeguridad.UAD) {
            remision.setConsecutivoRecibidoUad(vacioANulo(req.getConsecutivoRecibidoUad()));
        }
        if (destino.esExterno()) {
            remision.setEntidadExterna(req.getEntidadExterna().trim());
            remision.setMedioNotificacion(vacioANulo(req.getMedioNotificacion()));
        }
        final RemisionSeguridad guardada = remisiones.save(remision);
        historial.registrar(registro, actor, AccionEventoSeguridad.REMISION, registro.getEstado(),
                destino.getNombre(), null);
        if (destino == DestinoRemisionSeguridad.UAD) {
            publicarNoticia(guardada);
        }
        return RemisionSeguridadResponse.desde(guardada);
    }

    /** Analista, coordinación y ADMIN ven todas; la Central, las de sus actuaciones. */
    @Transactional(readOnly = true)
    public List<RemisionSeguridadResponse> listar() {
        final SeguridadUsuarioActual.Actor actor = usuarioActual.actual();
        final List<RemisionSeguridad> lista = actor.veTodo()
                ? remisiones.findTop200ByOrderByFechaRemisionDesc()
                : remisiones.findTop200ByRegistroCreatedByOrderByFechaRemisionDesc(actor.email());
        return lista.stream().map(RemisionSeguridadResponse::desde).toList();
    }

    /** Lo que Seguridad envió al área de quien consulta. */
    @Transactional(readOnly = true)
    public List<RemisionRecibidaResponse> recibidas(final Authentication auth) {
        final var roles = auth.getAuthorities().stream().map(GrantedAuthority::getAuthority).collect(Collectors.toSet());
        final boolean admin = roles.contains("ROLE_ADMIN");
        final List<DestinoRemisionSeguridad> destinos = new ArrayList<>();
        if (admin || roles.contains("ROLE_EA_COORDINACION")) destinos.add(DestinoRemisionSeguridad.EQUIPO_ATENCION);
        if (admin || roles.contains("ROLE_ALMA_APH")) destinos.add(DestinoRemisionSeguridad.LINEA_ALMA);
        if (destinos.isEmpty()) {
            throw new AccesoDenegadoException("Su rol no recibe remisiones de Seguridad.");
        }
        return remisiones.findTop200ByDestinoInOrderByFechaRemisionDesc(destinos).stream()
                .map(RemisionSeguridadService::recibida).toList();
    }

    @Transactional
    public RemisionSeguridadResponse registrarConsecutivo(final Long id, final String consecutivo) {
        analista();
        final RemisionSeguridad remision = deUad(id);
        remision.setConsecutivoRecibidoUad(consecutivo.trim());
        return RemisionSeguridadResponse.desde(remision);
    }

    @Transactional
    public RemisionSeguridadResponse registrarRadicado(final Long id, final RadicadoUadRequest req) {
        analista();
        final RemisionSeguridad remision = deUad(id);
        remision.setRadicadoDisciplinarioUad(req.getRadicado().trim());
        remision.setEstadoProcesoUad(req.getEstado().trim());
        return RemisionSeguridadResponse.desde(remision);
    }

    @Transactional
    public RequerimientoUadResponse registrarRequerimiento(final RegistrarRequerimientoUadRequest req) {
        final SeguridadUsuarioActual.Actor actor = analista();
        final ErroresCampo errores = new ErroresCampo();
        final TipoRequerimientoUad tipo = errores.codigo(TipoRequerimientoUad.class, req.getTipoRequerimiento(),
                "tipoRequerimiento", true);
        final Instant audiencia = errores.fecha(req.getFechaAudiencia(), "fechaAudiencia");
        errores.lanzarSiHay();
        final RemisionSeguridad remision = deUad(req.getIdRemision());

        final RequerimientoUadSeguridad nuevo = new RequerimientoUadSeguridad();
        nuevo.setRemision(remision);
        nuevo.setTipoRequerimiento(tipo);
        nuevo.setPersonaRequerida(req.getPersonaRequerida().trim());
        nuevo.setCedulaPersonaRequerida(req.getCedulaPersonaRequerida().trim());
        nuevo.setFechaAudiencia(audiencia);
        nuevo.setObservaciones(vacioANulo(req.getObservaciones()));
        nuevo.setFechaRegistro(Instant.now());
        nuevo.setUsuarioRegistro(actor.email());
        final RequerimientoUadSeguridad guardado = requerimientos.save(nuevo);
        historial.registrar(remision.getRegistro(), actor, AccionEventoSeguridad.REQUERIMIENTO_UAD,
                remision.getRegistro().getEstado(), tipo.getNombre(), null);
        return RequerimientoUadResponse.desde(guardado);
    }

    @Transactional(readOnly = true)
    public List<RequerimientoUadResponse> listarRequerimientos(final Long idRemision) {
        if (!usuarioActual.actual().veTodo()) {
            throw new AccesoDenegadoException("Solo el analista y la coordinación consultan los requerimientos.");
        }
        final List<RequerimientoUadSeguridad> lista = idRemision == null
                ? requerimientos.findTop200ByOrderByFechaRegistroDesc()
                : requerimientos.findByRemisionIdOrderByFechaRegistroDesc(idRemision);
        return lista.stream().map(RequerimientoUadResponse::desde).toList();
    }

    private SeguridadUsuarioActual.Actor analista() {
        final SeguridadUsuarioActual.Actor actor = usuarioActual.actual();
        if (actor.perfil() != PerfilSeguridad.ANALISTA && actor.perfil() != PerfilSeguridad.ADMIN) {
            throw new AccesoDenegadoException("Solo el analista gestiona la remisión a la UAD.");
        }
        return actor;
    }

    private RemisionSeguridad deUad(final Long id) {
        final RemisionSeguridad remision = remisiones.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Remisión no encontrada."));
        if (remision.getDestino() != DestinoRemisionSeguridad.UAD) {
            throw new ConflictoEstadoException("La remisión no es a la UAD.");
        }
        return remision;
    }

    private void publicarNoticia(final RemisionSeguridad remision) {
        final RegistroSeguridad registro = remision.getRegistro();
        final PersonaRegistroSeguridad agresor = registro.persona(registro.getRolPersona() == RolPersonaReportada.PRESUNTO_AGRESOR
                ? ParticipacionPersonaSeguridad.ATENDIDA : ParticipacionPersonaSeguridad.PRESUNTO_AGRESOR).orElse(null);
        eventos.publishEvent(new UadRadicacionService.RemisionSeguridadUadEvent(
                remision.getId(),
                registro.getCaso() == null ? null : registro.getCaso().getCodigo(),
                "Remitida por Seguridad a Personas y Bienes (" + registro.getConsecutivo() + "). "
                        + registro.getDescripcionHechos(),
                registro.getLugarHechos(),
                agresor == null ? null : nombre(agresor),
                UadMapeoVinculacion.desdeVinculoUdeA(agresor == null ? null : agresor.getVinculoUdeA())));
    }

    private static RemisionRecibidaResponse recibida(final RemisionSeguridad r) {
        final RegistroSeguridad registro = r.getRegistro();
        final PersonaRegistroSeguridad victima = registro.persona(registro.getRolPersona() == RolPersonaReportada.VICTIMA
                ? ParticipacionPersonaSeguridad.ATENDIDA : ParticipacionPersonaSeguridad.VICTIMA).orElse(null);
        return new RemisionRecibidaResponse(r.getId(), registro.getConsecutivo(), r.getFechaRemision(), r.getDestino(),
                victima == null ? null : nombre(victima),
                victima == null ? null : victima.getNumeroDocumento(),
                victima == null ? null : victima.getTelefono(),
                r.getMotivo(),
                registro.getCaso() == null ? null : registro.getCaso().getCodigo());
    }

    private static String nombre(final PersonaRegistroSeguridad p) {
        final String partes = Stream.of(p.getPrimerNombre(), p.getSegundoNombre(), p.getPrimerApellido(), p.getSegundoApellido())
                .filter(Objects::nonNull).filter(StringUtils::hasText).collect(Collectors.joining(" "));
        return partes.isEmpty() ? vacioANulo(p.getNombreCompleto()) : partes;
    }

    private static String vacioANulo(final String valor) {
        return StringUtils.hasText(valor) ? valor.trim() : null;
    }
}
