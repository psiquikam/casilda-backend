package co.edu.udea.casilda.dto.request.seguridad;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class CrearRemisionSeguridadRequest {

    @NotNull(message = "Indique la actuación.")
    private Long idRegistroSeguridad;

    @NotBlank(message = "Seleccione el destino.")
    private String destino;

    @NotBlank(message = "Escriba el motivo.")
    @Size(min = 10, max = 1000, message = "Debe tener entre 10 y 1000 caracteres.")
    private String motivo;

    @Size(max = 30, message = "Máximo 30 caracteres.")
    private String consecutivoRecibidoUad;

    @Size(max = 100, message = "Máximo 100 caracteres.")
    private String entidadExterna;

    @Size(max = 100, message = "Máximo 100 caracteres.")
    private String medioNotificacion;
}
