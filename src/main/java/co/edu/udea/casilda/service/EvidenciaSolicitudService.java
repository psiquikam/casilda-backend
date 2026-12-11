package co.edu.udea.casilda.service;

import co.edu.udea.casilda.dto.response.EvidenciaSolicitudResponse;
import co.edu.udea.casilda.exception.FieldValidationException;
import co.edu.udea.casilda.exception.ResourceNotFoundException;
import co.edu.udea.casilda.model.entity.EvidenciaSolicitudAtencion;
import co.edu.udea.casilda.model.entity.SolicitudAtencion;
import co.edu.udea.casilda.model.entity.Usuario;
import co.edu.udea.casilda.repository.EvidenciaSolicitudAtencionRepository;
import co.edu.udea.casilda.repository.SolicitudAtencionRepository;
import co.edu.udea.casilda.repository.UsuarioRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.Resource;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Objects;

/**
 * Archivos adjuntos a solicitudes de acompañamiento (contrato SPyB, Parte B §3.2). Mismos límites que
 * {@code POST /reportes}: máximo {@value #MAX_EVIDENCIAS} por solicitud, 10 MB cada uno y 25 MB por envío.
 * Quien no es del Equipo de Atención solo actúa sobre las solicitudes que radicó; las ajenas responden 404.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class EvidenciaSolicitudService {

    static final int MAX_EVIDENCIAS = 5;

    private final SolicitudAtencionRepository solicitudes;
    private final EvidenciaSolicitudAtencionRepository evidencias;
    private final UsuarioRepository usuarios;
    private final ReporteEvidenciaStorageService almacen;

    @Transactional
    public List<EvidenciaSolicitudResponse> adjuntar(final Long idSolicitud, final List<MultipartFile> archivos) {
        final SolicitudAtencion solicitud = accesible(idSolicitud);
        final List<MultipartFile> validos = archivos == null ? List.of()
                : archivos.stream().filter(Objects::nonNull).filter(a -> !a.isEmpty()).toList();
        if (validos.isEmpty()) {
            throw new FieldValidationException(Map.of("archivos", "Seleccione al menos un archivo."));
        }
        if (evidencias.countBySolicitudId(idSolicitud) + validos.size() > MAX_EVIDENCIAS) {
            throw new FieldValidationException(Map.of("archivos",
                    "Cada solicitud admite máximo " + MAX_EVIDENCIAS + " archivos."));
        }
        final List<String> escritos = new ArrayList<>();
        try {
            almacen.validarCantidadYTamanoTotal(validos);
            final List<EvidenciaSolicitudAtencion> nuevas = new ArrayList<>();
            for (MultipartFile archivo : validos) {
                final ReporteEvidenciaStorageService.StoredEvidence guardado = almacen.guardar(archivo);
                escritos.add(guardado.nombreAlmacenado());
                final EvidenciaSolicitudAtencion evidencia = new EvidenciaSolicitudAtencion();
                evidencia.setSolicitud(solicitud);
                evidencia.setNombreOriginal(guardado.nombreOriginal());
                evidencia.setNombreAlmacenado(guardado.nombreAlmacenado());
                evidencia.setTipoContenido(guardado.tipoContenido());
                evidencia.setTamanoBytes(guardado.tamanoBytes());
                nuevas.add(evidencia);
            }
            evidencias.saveAllAndFlush(nuevas);
            log.info("{} evidencia(s) adjuntas a la solicitud {}", nuevas.size(), idSolicitud);
            return nuevas.stream().map(EvidenciaSolicitudService::aRespuesta).toList();
        } catch (IllegalArgumentException ex) {
            escritos.forEach(almacen::eliminar);
            throw new FieldValidationException(Map.of("archivos", ex.getMessage()));
        } catch (RuntimeException ex) {
            escritos.forEach(almacen::eliminar);
            throw ex;
        }
    }

    @Transactional(readOnly = true)
    public List<EvidenciaSolicitudResponse> listar(final Long idSolicitud) {
        return evidencias.findBySolicitudIdOrderByIdAsc(idSolicitud).stream()
                .map(EvidenciaSolicitudService::aRespuesta).toList();
    }

    @Transactional(readOnly = true)
    public Descarga descargar(final Long idSolicitud, final Long idEvidencia) {
        accesible(idSolicitud);
        final EvidenciaSolicitudAtencion evidencia = evidencias.findByIdAndSolicitudId(idEvidencia, idSolicitud)
                .orElseThrow(() -> new ResourceNotFoundException("Evidencia no encontrada."));
        try {
            return new Descarga(almacen.cargar(evidencia.getNombreAlmacenado()), evidencia.getNombreOriginal(),
                    evidencia.getTipoContenido());
        } catch (IllegalArgumentException | NoSuchElementException ex) {
            throw new ResourceNotFoundException("Evidencia no disponible.");
        }
    }

    public record Descarga(Resource recurso, String nombre, String tipo) {
    }

    private SolicitudAtencion accesible(final Long idSolicitud) {
        final SolicitudAtencion solicitud = solicitudes.findById(idSolicitud)
                .orElseThrow(() -> new ResourceNotFoundException("Solicitud no encontrada con ID: " + idSolicitud));
        if (SolicitudAcceso.soloPropias()) {
            final Authentication auth = SecurityContextHolder.getContext().getAuthentication();
            final Long usuarioId = auth == null ? null
                    : usuarios.findByEmail(auth.getName()).map(Usuario::getId).orElse(null);
            final Usuario creador = solicitud.getUsuarioCreacion();
            if (usuarioId == null || creador == null || !usuarioId.equals(creador.getId())) {
                throw new ResourceNotFoundException("Solicitud no encontrada con ID: " + idSolicitud);
            }
        }
        return solicitud;
    }

    private static EvidenciaSolicitudResponse aRespuesta(final EvidenciaSolicitudAtencion e) {
        return EvidenciaSolicitudResponse.builder()
                .id(e.getId())
                .nombre(e.getNombreOriginal())
                .tamano(e.getTamanoBytes())
                .tipo(e.getTipoContenido())
                .build();
    }
}
