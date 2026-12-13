package co.edu.udea.casilda.dto.request.seguridad;

import com.fasterxml.jackson.annotation.JsonAlias;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * Motivo de una decisión del analista: {@code declarar-independiente} envía {@code motivo} y
 * {@code solicitar-subsanacion} envía {@code motivoSubsanacion}.
 */
@Data
public class MotivoRequest {

    @JsonAlias("motivoSubsanacion")
    @NotBlank(message = "Escriba el motivo.")
    @Size(min = 10, max = 4000, message = "El motivo debe tener entre 10 y 4000 caracteres.")
    private String motivo;
}
