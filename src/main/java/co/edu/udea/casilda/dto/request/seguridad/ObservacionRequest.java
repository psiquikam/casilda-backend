package co.edu.udea.casilda.dto.request.seguridad;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * Cuerpo de {@code POST /seguridad/registros/{id}/observaciones}. El origen (analista o Central) se toma de la
 * sesión; el campo {@code origen} del cuerpo se ignora.
 */
@Data
public class ObservacionRequest {

    @NotBlank(message = "Escriba la observación.")
    @Size(min = 3, max = 4000, message = "La observación debe tener entre 3 y 4000 caracteres.")
    private String texto;

    private String origen;
}
