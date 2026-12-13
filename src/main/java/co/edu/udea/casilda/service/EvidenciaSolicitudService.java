package co.edu.udea.casilda.service;

import co.edu.udea.casilda.exception.ResourceNotFoundException;
import co.edu.udea.casilda.model.entity.EvidenciaSolicitud;
import co.edu.udea.casilda.model.entity.SolicitudAtencion;
import co.edu.udea.casilda.repository.EvidenciaSolicitudRepository;
import co.edu.udea.casilda.repository.SolicitudAtencionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;

import java.util.ArrayList;
import java.util.List;

@Service
@RequiredArgsConstructor
public class EvidenciaSolicitudService {
    private static final long MAX_TOTAL = 100L * 1024 * 1024;
    private static final int MAX_ARCHIVOS = 5;

    private final SolicitudAtencionRepository solicitudes;
    private final EvidenciaSolicitudRepository evidencias;
    private final SolicitudAcompanamientoService acceso;
    private final ReporteEvidenciaStorageService almacenamiento;

    public record Datos(Long id, String nombre, String tipoContenido, long tamanoBytes) {}
    public record Descarga(Resource contenido, String nombre, String tipoContenido) {}

    @Transactional
    public List<Datos> adjuntar(Long solicitudId, List<MultipartFile> archivos) {
        SolicitudAtencion solicitud = solicitudes.findByIdForUpdate(solicitudId)
                .orElseThrow(() -> new ResourceNotFoundException("Solicitud no encontrada"));
        acceso.exigirAccesoAdjuntar(solicitud);
        if (archivos == null || archivos.isEmpty()) {
            throw new IllegalArgumentException("Seleccione al menos una evidencia");
        }
        almacenamiento.validarCantidadYTamanoTotal(archivos);
        List<EvidenciaSolicitud> existentes = evidencias.findBySolicitudIdOrderByIdAsc(solicitudId);
        if (existentes.size() + archivos.size() > MAX_ARCHIVOS) {
            throw new IllegalArgumentException("Se permiten máximo 5 evidencias por solicitud");
        }
        long total = existentes.stream().mapToLong(EvidenciaSolicitud::getTamanoBytes).sum()
                + archivos.stream().mapToLong(MultipartFile::getSize).sum();
        if (total > MAX_TOTAL) {
            throw new IllegalArgumentException("Las evidencias superan el tamaño total máximo de 100 MB");
        }

        List<EvidenciaSolicitud> nuevas = new ArrayList<>();
        for (MultipartFile archivo : archivos) {
            var guardado = almacenamiento.guardar(archivo);
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCompletion(int estado) {
                    if (estado != STATUS_COMMITTED) {
                        almacenamiento.eliminar(guardado.nombreAlmacenado());
                    }
                }
            });
            if (guardado.nombreOriginal().length() > 255) {
                throw new IllegalArgumentException("El nombre del archivo supera 255 caracteres");
            }
            EvidenciaSolicitud evidencia = new EvidenciaSolicitud();
            evidencia.setSolicitud(solicitud);
            evidencia.setNombreOriginal(guardado.nombreOriginal());
            evidencia.setNombreAlmacenado(guardado.nombreAlmacenado());
            evidencia.setTipoContenido(guardado.tipoContenido());
            evidencia.setTamanoBytes(guardado.tamanoBytes());
            nuevas.add(evidencia);
        }
        return evidencias.saveAllAndFlush(nuevas).stream().map(this::datos).toList();
    }

    @Transactional(readOnly = true)
    public List<Datos> listar(Long solicitudId) {
        SolicitudAtencion solicitud = solicitudes.findById(solicitudId)
                .orElseThrow(() -> new ResourceNotFoundException("Solicitud no encontrada"));
        acceso.exigirAccesoLectura(solicitud);
        return evidencias.findBySolicitudIdOrderByIdAsc(solicitudId).stream().map(this::datos).toList();
    }

    @Transactional(readOnly = true)
    public Descarga descargar(Long solicitudId, Long evidenciaId) {
        SolicitudAtencion solicitud = solicitudes.findById(solicitudId)
                .orElseThrow(() -> new ResourceNotFoundException("Solicitud no encontrada"));
        acceso.exigirAccesoLectura(solicitud);
        EvidenciaSolicitud evidencia = evidencias.findByIdAndSolicitudId(evidenciaId, solicitudId)
                .orElseThrow(() -> new ResourceNotFoundException("Evidencia no encontrada"));
        return new Descarga(almacenamiento.cargar(evidencia.getNombreAlmacenado()),
                evidencia.getNombreOriginal(), evidencia.getTipoContenido());
    }

    private Datos datos(EvidenciaSolicitud evidencia) {
        return new Datos(evidencia.getId(), evidencia.getNombreOriginal(),
                evidencia.getTipoContenido(), evidencia.getTamanoBytes());
    }
}
