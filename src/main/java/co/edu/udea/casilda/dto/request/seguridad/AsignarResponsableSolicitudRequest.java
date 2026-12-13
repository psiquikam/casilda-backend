package co.edu.udea.casilda.dto.request.seguridad;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * Cuerpo de {@code PATCH /seguridad/solicitudes-acompanamiento/{id}/asignacion}: responsable operativo de
 * Seguridad que atenderá la solicitud.
 */
@Data
public class AsignarResponsableSolicitudRequest {

    @NotBlank(message = "Escriba el nombre completo.")
    @Size(max = 255, message = "El nombre no puede superar 255 caracteres.")
    private String nombreCompleto;

    @NotBlank(message = "Escriba el cargo.")
    @Size(max = 150, message = "El cargo no puede superar 150 caracteres.")
    private String cargo;

    @NotBlank(message = "Escriba el correo.")
    @Email(message = "Verifique que el correo tenga el formato nombre@dominio.com.")
    @Size(max = 150, message = "El correo no puede superar 150 caracteres.")
    private String correo;

    @NotBlank(message = "Escriba el celular.")
    @Pattern(regexp = "^[0-9]{7,12}$", message = "Escriba solo números (de 7 a 12 dígitos).")
    private String celular;
}
