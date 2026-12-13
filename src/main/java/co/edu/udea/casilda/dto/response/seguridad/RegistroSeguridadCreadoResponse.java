package co.edu.udea.casilda.dto.response.seguridad;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.OffsetDateTime;

/**
 * Respuesta de {@code POST /seguridad/registros}.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class RegistroSeguridadCreadoResponse {
    private Long id;
    private String consecutivo;
    private String estado;
    private OffsetDateTime fechaReporte;
    private String mensaje;
}
