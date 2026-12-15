package co.edu.udea.casilda.dto.response;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.List;

/**
 * Un reporte visto por quien lo hizo (HU-04). El resumen del listado no lleva el relato completo; el detalle
 * sí, porque es de la propia persona. Nunca incluye datos de terceras personas ni de la gestión interna.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class MiReporteResponse {
    private String codigo;
    private Instant fechaRegistro;
    /** {@code SOLICITADA} o {@code ACTIVA}. */
    private String estado;
    /** Texto para mostrar: «Recibido, en revisión» o «Ruta activada». */
    private String estadoEtiqueta;
    private String rutaActivacion;
    /** Primeras palabras del relato (listado). */
    private String resumen;
    private int cantidadEvidencias;
    // Solo en el detalle:
    private String descripcionHechos;
    private String lugar;
    private List<Evidencia> evidencias;

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class Evidencia {
        private String nombre;
        private long tamano;
    }
}
