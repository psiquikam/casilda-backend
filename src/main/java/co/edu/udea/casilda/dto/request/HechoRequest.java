package co.edu.udea.casilda.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

/**
 * DTO de entrada para registrar un hecho asociado al caso.
 */
@Data
public class HechoRequest {

    private String fecha;

    @NotNull
    private String lugar;

    @NotBlank
    private String descripcion;
}
