package co.edu.udea.casilda.service;

import co.edu.udea.casilda.exception.AtencionAlmaException;
import co.edu.udea.casilda.model.entity.AtencionAlmaAph;
import co.edu.udea.casilda.model.entity.EvidenciaAtencionAlma;
import co.edu.udea.casilda.repository.EvidenciaAtencionAlmaRepository;
import com.fasterxml.jackson.databind.JsonNode;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class EvidenciaAtencionAlmaService {
    private final AtencionAlmaService atenciones;
    private final EvidenciaAtencionAlmaRepository evidencias;
    private final ReporteEvidenciaStorageService almacenamiento;

    @Transactional
    public JsonNode adjuntar(String codigo, List<MultipartFile> archivos, Authentication auth) {
        AtencionAlmaAph atencion = editable(codigo, auth);
        if (archivos == null || archivos.size() != 1) {
            throw atenciones.validacion(Map.of("evidencias", "La atención admite un único archivo PDF."));
        }
        MultipartFile archivo = archivos.getFirst();
        if (archivo.getSize() > 10L * 1024 * 1024) {
            throw new AtencionAlmaException(HttpStatus.PAYLOAD_TOO_LARGE, "EVIDENCIA_DEMASIADO_GRANDE",
                    "El archivo no puede superar 10 MB.", Map.of());
        }
        if (evidencias.findByAtencionId(atencion.getId()).isPresent()) {
            throw atenciones.validacion(Map.of("evidencias", "La atención admite un único archivo PDF."));
        }
        if (!"application/pdf".equalsIgnoreCase(archivo.getContentType())) {
            throw atenciones.validacion(Map.of("evidencias", "Seleccione un archivo PDF."));
        }
        ReporteEvidenciaStorageService.StoredEvidence guardado;
        try {
            guardado = almacenamiento.guardar(archivo);
        } catch (IllegalArgumentException ex) {
            throw atenciones.validacion(Map.of("evidencias", ex.getMessage()));
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int estado) {
                if (estado != STATUS_COMMITTED) {
                    almacenamiento.eliminar(guardado.nombreAlmacenado());
                }
            }
        });
        if (guardado.nombreOriginal().length() > 255) {
            throw atenciones.validacion(Map.of("evidencias", "El nombre del archivo supera 255 caracteres."));
        }
        Instant ahora = Instant.now();
        EvidenciaAtencionAlma evidencia = new EvidenciaAtencionAlma();
        evidencia.setAtencion(atencion);
        evidencia.setNombreOriginal(guardado.nombreOriginal());
        evidencia.setNombreAlmacenado(guardado.nombreAlmacenado());
        evidencia.setTipoContenido(guardado.tipoContenido());
        evidencia.setTamanoBytes(guardado.tamanoBytes());
        evidencia.setFechaRegistro(ahora);
        evidencias.saveAndFlush(evidencia);
        actualizarAtencion(atencion, auth, ahora);
        return atenciones.respuesta(atencion, auth);
    }

    @Transactional
    public JsonNode eliminar(String codigo, String idEvidencia, Authentication auth) {
        AtencionAlmaAph atencion = editable(codigo, auth);
        EvidenciaAtencionAlma evidencia = evidencias.findByAtencionId(atencion.getId())
                .filter(e -> ("EVI-%04d".formatted(e.getId())).equals(idEvidencia))
                .orElseThrow(() -> new AtencionAlmaException(HttpStatus.NOT_FOUND, "EVIDENCIA_NO_ENCONTRADA",
                        "No se encontró la evidencia.", Map.of()));
        evidencias.delete(evidencia);
        evidencias.flush();
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                almacenamiento.eliminar(evidencia.getNombreAlmacenado());
            }
        });
        actualizarAtencion(atencion, auth, Instant.now());
        return atenciones.respuesta(atencion, auth);
    }

    private AtencionAlmaAph editable(String codigo, Authentication auth) {
        atenciones.verificarRol(auth, Set.of("ADMIN", "COORDINADOR", "TECNICO_APH"));
        AtencionAlmaAph atencion = atenciones.buscar(codigo, true);
        atenciones.verificarPropiedad(atencion, auth);
        if (!Set.of("BORRADOR", "EN_GESTION_APH").contains(atencion.getEstado())) {
            throw new AtencionAlmaException(HttpStatus.UNPROCESSABLE_ENTITY, "ATENCION_NO_EDITABLE",
                    "La atención no se puede editar en su estado actual.", Map.of("estado", atencion.getEstado()));
        }
        return atencion;
    }

    private void actualizarAtencion(AtencionAlmaAph atencion, Authentication auth, Instant ahora) {
        atencion.setVersion(atencion.getVersion() + 1);
        atencion.setFechaActualizacion(ahora);
        atenciones.registrarEvento(atencion, atenciones.usuario(auth), "ACTUALIZACION", ahora);
    }
}
