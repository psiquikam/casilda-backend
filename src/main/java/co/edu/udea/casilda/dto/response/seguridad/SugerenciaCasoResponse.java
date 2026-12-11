package co.edu.udea.casilda.dto.response.seguridad;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * Caso CASILDA cuya persona coincide con el documento consultado. Solo datos para decidir la vinculación:
 * sin hechos, agresor ni notas del expediente.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class SugerenciaCasoResponse {
    private Long idCaso;
    private String codigoCaso;
    private LocalDateTime fechaApertura;
    private String estado;
}
