package co.edu.udea.casilda.dto.request.seguridad;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * Cuerpo de {@code POST /seguridad/registros/{id}/vincular-caso}: la vinculación siempre es manual y justificada
 * (RF-SPB-039..042).
 */
@Data
public class VincularCasoRequest {

    @NotNull(message = "Seleccione el caso.")
    private Long idCaso;

    @NotBlank(message = "Justifique la vinculación.")
    @Size(min = 10, max = 4000, message = "La justificación debe tener entre 10 y 4000 caracteres.")
    private String criterioJustificacion;
}
