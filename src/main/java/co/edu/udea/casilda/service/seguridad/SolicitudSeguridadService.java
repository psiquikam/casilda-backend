package co.edu.udea.casilda.service.seguridad;

import co.edu.udea.casilda.dto.request.seguridad.AsignarResponsableSolicitudRequest;
import co.edu.udea.casilda.dto.response.seguridad.ListaSeguridadResponse;
import co.edu.udea.casilda.dto.response.seguridad.SolicitudAcompanamientoSpybResponse;
import co.edu.udea.casilda.exception.AccesoDenegadoException;
import co.edu.udea.casilda.exception.FieldValidationException;
import co.edu.udea.casilda.exception.ResourceNotFoundException;
import co.edu.udea.casilda.model.entity.Persona;
import co.edu.udea.casilda.model.entity.SolicitudAtencion;
import co.edu.udea.casilda.model.entity.seguridad.SolicitudSeguridad;
import co.edu.udea.casilda.model.enums.TipoSolicitud;
import co.edu.udea.casilda.model.enums.seguridad.AccionEventoSeguridad;
import co.edu.udea.casilda.model.enums.seguridad.PerfilSeguridad;
import co.edu.udea.casilda.repository.seguridad.SolicitudSeguridadRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.EnumSet;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Bandeja SPyB de solicitudes de acompañamiento (contrato SPyB, Parte A §1). Analista, Central, coordinación y
 * ADMIN ven todas las que se radicaron desde SPyB, con quién las registró. La asignación es el responsable
 * operativo de Seguridad y solo la hacen la Central o el analista.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class SolicitudSeguridadService {

    private static final int MAX_PAGINA = 100;
    private static final Set<PerfilSeguridad> PUEDEN_ASIGNAR = EnumSet.of(PerfilSeguridad.CENTRAL, PerfilSeguridad.ANALISTA,
            PerfilSeguridad.ADMIN);

    private final SolicitudSeguridadRepository repository;
    private final SeguridadUsuarioActual usuarioActual;
    private final HistorialSeguridadService historial;

    @Transactional(readOnly = true)
    public ListaSeguridadResponse<SolicitudAcompanamientoSpybResponse> listar(final Boolean asignada, final int page,
                                                                            final int size) {
        usuarioActual.actual();
        if (page < 0 || size < 1 || size > MAX_PAGINA) {
            throw new FieldValidationException(Map.of("filtros",
                    "Use page ≥ 0 y size entre 1 y " + MAX_PAGINA + "."));
        }
        final Pageable pagina = PageRequest.of(page, size,
                Sort.by(Sort.Order.desc("solicitud.fechaCreacion"), Sort.Order.desc("id")));
        final Page<SolicitudSeguridad> resultado = asignada == null ? repository.findAllBy(pagina)
                : asignada ? repository.findByFechaAsignacionIsNotNull(pagina)
                : repository.findByFechaAsignacionIsNull(pagina);
        return ListaSeguridadResponse.<SolicitudAcompanamientoSpybResponse>builder()
                .items(resultado.getContent().stream().map(this::aRespuesta).toList())
                .total(resultado.getTotalElements())
                .page(page)
                .size(size)
                .build();
    }

    @Transactional
    public SolicitudAcompanamientoSpybResponse asignar(final Long idSolicitud, final AsignarResponsableSolicitudRequest req) {
        final SeguridadUsuarioActual.Actor actor = usuarioActual.actual();
        if (!PUEDEN_ASIGNAR.contains(actor.perfil())) {
            throw new AccesoDenegadoException("Solo la Central o el analista asignan solicitudes.");
        }
        final SolicitudSeguridad datos = repository.findBySolicitudId(idSolicitud)
                .orElseThrow(() -> new ResourceNotFoundException("Solicitud SPyB no encontrada."));
        final String anterior = datos.getResponsableNombre();
        datos.setResponsableNombre(req.getNombreCompleto().trim());
        datos.setResponsableCargo(req.getCargo().trim());
        datos.setResponsableCorreo(req.getCorreo().trim());
        datos.setResponsableCelular(req.getCelular().trim());
        datos.setAsignadaPor(actor.perfil());
        datos.setFechaAsignacion(Instant.now());
        repository.saveAndFlush(datos);
        historial.registrar("SOL-" + idSolicitud, actor.nombre(), AccionEventoSeguridad.SOLICITUD_ASIGNADA,
                anterior == null ? "Asignación del responsable operativo." : "Reasignación del responsable operativo.",
                anterior == null ? null : Map.of("responsable", Map.of("antes", anterior, "despues", datos.getResponsableNombre())));
        log.info("Solicitud {} asignada por {}", idSolicitud, actor.perfil());
        return aRespuesta(datos);
    }

    private SolicitudAcompanamientoSpybResponse aRespuesta(final SolicitudSeguridad datos) {
        final SolicitudAtencion s = datos.getSolicitud();
        final Persona p = s.getSolicitante();
        return SolicitudAcompanamientoSpybResponse.builder()
                .id(s.getId())
                .codigo("SOL-" + s.getId())
                .tipo(s.getTipoSolicitud() != null && TipoSolicitud.esIndirecta(s.getTipoSolicitud().getId()) ? "Indirecta" : "Directa")
                .medio(s.getMedioSolicitud() == null ? null : s.getMedioSolicitud().getNombre())
                .solicitante(p == null ? null : Stream.of(p.getPrimerNombre(), p.getSegundoNombre(), p.getPrimerApellido(),
                        p.getSegundoApellido()).filter(Objects::nonNull).filter(v -> !v.isBlank()).collect(Collectors.joining(" ")))
                .documento(p == null ? null : p.getNumeroDocumento())
                .fechaRegistro(s.getFechaCreacion())
                .actor(datos.getRegistradaPor().name())
                .version(datos.getVersion())
                .asignacion(datos.getFechaAsignacion() == null ? null : SolicitudAcompanamientoSpybResponse.Asignacion.builder()
                        .nombreCompleto(datos.getResponsableNombre())
                        .cargo(datos.getResponsableCargo())
                        .correo(datos.getResponsableCorreo())
                        .celular(datos.getResponsableCelular())
                        .asignadoPor(datos.getAsignadaPor() == null ? null : datos.getAsignadaPor().name())
                        .fecha(RegistroSeguridadMapper.local(datos.getFechaAsignacion()))
                        .build())
                .build();
    }
}
