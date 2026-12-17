package co.edu.udea.casilda.dto.request.seguridad;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class RadicadoUadRequest {

    @NotBlank(message = "Escriba el radicado.")
    @Size(max = 100, message = "Máximo 100 caracteres.")
    private String radicado;

    @NotBlank(message = "Escriba el estado del proceso.")
    @Size(max = 100, message = "Máximo 100 caracteres.")
    private String estado;
}
