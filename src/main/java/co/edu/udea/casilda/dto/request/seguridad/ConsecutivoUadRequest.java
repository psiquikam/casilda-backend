package co.edu.udea.casilda.dto.request.seguridad;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class ConsecutivoUadRequest {

    @NotBlank(message = "Escriba el consecutivo.")
    @Size(max = 30, message = "Máximo 30 caracteres.")
    private String consecutivo;
}
