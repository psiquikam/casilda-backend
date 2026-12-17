package co.edu.udea.casilda.dto.request.seguridad;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class RegistrarRequerimientoUadRequest {

    @NotNull(message = "Indique la remisión.")
    private Long idRemision;

    @NotBlank(message = "Seleccione el tipo de requerimiento.")
    private String tipoRequerimiento;

    @NotBlank(message = "Indique la persona requerida.")
    @Size(max = 255, message = "Máximo 255 caracteres.")
    private String personaRequerida;

    @NotBlank(message = "Indique el documento.")
    @Size(max = 50, message = "Máximo 50 caracteres.")
    private String cedulaPersonaRequerida;

    private String fechaAudiencia;

    @Size(max = 2000, message = "Máximo 2000 caracteres.")
    private String observaciones;
}
