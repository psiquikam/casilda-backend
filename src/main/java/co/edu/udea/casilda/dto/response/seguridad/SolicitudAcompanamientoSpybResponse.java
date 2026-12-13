package co.edu.udea.casilda.dto.response.seguridad;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.time.OffsetDateTime;

/**
 * Solicitud radicada desde SPyB, con la forma de {@code SolicitudAcompanamientoSpyb} del front. Solo datos
 * mínimos: sin hechos, contacto ni datos del caso (Parte B §7).
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class SolicitudAcompanamientoSpybResponse {
    private Long id;
    private String codigo;
    /** {@code Directa} o {@code Indirecta}. */
    private String tipo;
    /** Nombre del medio: {@code Presencial} o {@code Virtual}. */
    private String medio;
    private String solicitante;
    private String documento;
    private LocalDateTime fechaRegistro;
    /** Quién la radicó: CENTRAL, ANALISTA o COORDINACION. */
    private String actor;
    private Long version;
    private Asignacion asignacion;

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class Asignacion {
        private String nombreCompleto;
        private String cargo;
        private String correo;
        private String celular;
        private String asignadoPor;
        private OffsetDateTime fecha;
    }
}
