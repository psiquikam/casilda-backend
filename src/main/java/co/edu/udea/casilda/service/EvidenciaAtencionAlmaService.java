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
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class EvidenciaAtencionAlmaService {
    /** Límites acordados con el frontend (contrato de revisión de flujos, §3). */
    static final int MAX_ARCHIVOS = 5;
    static final long MAX_BYTES_ARCHIVO = 10L * 1024 * 1024;
    static final long MAX_BYTES_TOTAL = 25L * 1024 * 1024;
    private static final List<String> TIPOS_PERMITIDOS_ORDENADOS =
            List.of("application/pdf", "image/jpeg", "image/png");
    private static final Set<String> TIPOS_PERMITIDOS = Set.copyOf(TIPOS_PERMITIDOS_ORDENADOS);
    private final AtencionAlmaService atenciones;
    private final EvidenciaAtencionAlmaRepository evidencias;
    private final ReporteEvidenciaStorageService almacenamiento;

    @Transactional
    public JsonNode adjuntar(String codigo, List<MultipartFile> archivos, Authentication auth) {
        AtencionAlmaAph atencion = editable(codigo, auth);
        if (archivos == null || archivos.isEmpty()) {
            throw atenciones.validacion(Map.of("evidencias", "Adjunte al menos un archivo."));
        }
        List<EvidenciaAtencionAlma> guardadas = evidencias.findByAtencionIdOrderByIdAsc(atencion.getId());
        if (guardadas.size() + archivos.size() > MAX_ARCHIVOS) {
            throw new AtencionAlmaException(HttpStatus.UNPROCESSABLE_ENTITY, "EVIDENCIAS_MAXIMO",
                    "La atención admite máximo " + MAX_ARCHIVOS + " archivos.", Map.of("maximo", MAX_ARCHIVOS));
        }
        long total = guardadas.stream().mapToLong(EvidenciaAtencionAlma::getTamanoBytes).sum();
        for (MultipartFile archivo : archivos) {
            String nombre = archivo.getOriginalFilename() == null ? "" : archivo.getOriginalFilename();
            if (archivo.isEmpty()) {
                throw atenciones.validacion(Map.of("evidencias", "El archivo está vacío."));
            }
            if (archivo.getSize() > MAX_BYTES_ARCHIVO) {
                throw new AtencionAlmaException(HttpStatus.PAYLOAD_TOO_LARGE, "EVIDENCIA_DEMASIADO_GRANDE",
                        "Cada archivo puede pesar máximo 10 MB.",
                        Map.of("maximoBytes", MAX_BYTES_ARCHIVO, "nombre", nombre));
            }
            String tipo = archivo.getContentType() == null ? "" : archivo.getContentType().toLowerCase(Locale.ROOT);
            if (!TIPOS_PERMITIDOS.contains(tipo)) {
                throw tipoNoPermitido(nombre);
            }
            if (nombre.length() > 255) {
                throw atenciones.validacion(Map.of("evidencias", "El nombre del archivo supera 255 caracteres."));
            }
            total += archivo.getSize();
        }
        if (total > MAX_BYTES_TOTAL) {
            throw new AtencionAlmaException(HttpStatus.PAYLOAD_TOO_LARGE, "EVIDENCIAS_TOTAL_EXCEDIDO",
                    "Las evidencias de la atención no pueden superar 25 MB en total.",
                    Map.of("maximoBytes", MAX_BYTES_TOTAL));
        }

        // Todo o nada: si la transacción no confirma, se borran del disco los archivos ya copiados.
        List<String> almacenados = new ArrayList<>();
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int estado) {
                if (estado != STATUS_COMMITTED) {
                    almacenados.forEach(almacenamiento::eliminar);
                }
            }
        });
        Instant ahora = Instant.now();
        for (MultipartFile archivo : archivos) {
            ReporteEvidenciaStorageService.StoredEvidence guardado;
            try {
                guardado = almacenamiento.guardar(archivo);
            } catch (IllegalArgumentException ex) {
                // El almacenamiento compara la firma del archivo con el tipo declarado.
                throw tipoNoPermitido(archivo.getOriginalFilename() == null ? "" : archivo.getOriginalFilename());
            }
            almacenados.add(guardado.nombreAlmacenado());
            EvidenciaAtencionAlma evidencia = new EvidenciaAtencionAlma();
            evidencia.setAtencion(atencion);
            evidencia.setNombreOriginal(guardado.nombreOriginal());
            evidencia.setNombreAlmacenado(guardado.nombreAlmacenado());
            evidencia.setTipoContenido(guardado.tipoContenido());
            evidencia.setTamanoBytes(guardado.tamanoBytes());
            evidencia.setFechaRegistro(ahora);
            evidencias.save(evidencia);
        }
        evidencias.flush();
        actualizarAtencion(atencion, auth, ahora);
        return atenciones.respuesta(atencion, auth);
    }

    private AtencionAlmaException tipoNoPermitido(String nombre) {
        return new AtencionAlmaException(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "EVIDENCIA_TIPO_NO_PERMITIDO",
                "Solo se admiten archivos PDF, JPG o PNG.",
                Map.of("permitidos", TIPOS_PERMITIDOS_ORDENADOS, "nombre", nombre));
    }

    @Transactional
    public JsonNode eliminar(String codigo, String idEvidencia, Authentication auth) {
        AtencionAlmaAph atencion = editable(codigo, auth);
        EvidenciaAtencionAlma evidencia = evidencias.findByAtencionIdOrderByIdAsc(atencion.getId()).stream()
                .filter(e -> ("EVI-%04d".formatted(e.getId())).equals(idEvidencia))
                .findFirst()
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
        atenciones.verificarRol(auth, RolesAlma.OPERACION_APH);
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
