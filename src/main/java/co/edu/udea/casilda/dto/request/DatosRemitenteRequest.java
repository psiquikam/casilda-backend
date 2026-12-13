package co.edu.udea.casilda.dto.request;

import jakarta.persistence.Column;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * DTO para capturar datos del remitente (solicitudes indirectas)
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class DatosRemitenteRequest {

    @Column(name = "numerodocumento", nullable = false, length = 50, unique = true)
    private String numeroDocumento;

    @NotBlank(message = "El primer nombre del remitente es obligatorio")
    @Size(min = 2, max = 100, message = "El primer nombre debe tener entre 2 y 100 caracteres")
    private String primerNombre;

    @Size(max = 100, message = "El segundo nombre no puede exceder 100 caracteres")
    private String segundoNombre;

    @NotBlank(message = "El primer apellido del remitente es obligatorio")
    @Size(min = 2, max = 100, message = "El primer apellido debe tener entre 2 y 100 caracteres")
    private String primerApellido;

    @Size(max = 100, message = "El segundo apellido no puede exceder 100 caracteres")
    private String segundoApellido;

    private Integer tipoDocumentoId;

    /** Opcional desde el 4/12/2026: se exige este o {@link #vinculoRolInstitucional}. */
    private Integer cargoId;

    @Pattern(regexp = "ESTUDIANTE|DOCENTE|PERSONAL_ADMINISTRATIVO|DIRECTIVO|CONTRATISTA|EGRESADO|VIGILANCIA_SEGURIDAD|PROFESIONAL_BIENESTAR|OTRO",
            message = "Seleccione un vínculo o rol institucional válido.")
    private String vinculoRolInstitucional;

    @Size(max = 150, message = "El vínculo no puede superar 150 caracteres.")
    private String vinculoRolInstitucionalOtro;

    @Size(max = 5, message = "Seleccione máximo 5 relaciones.")
    private List<@Pattern(regexp = "EN_NOMBRE_AFECTADA|TESTIGO|CONOCIMIENTO_HECHOS|FUNCIONES_INSTITUCIONALES|SOLICITUD_AFECTADA",
            message = "Seleccione una relación válida.") String> relacionesConLaSituacion;

    /** Contacto de quien reporta: desde SPyB se exige al menos uno de los dos. */
    @Email(message = "Verifique que el correo tenga el formato nombre@dominio.com.")
    @Size(max = 150, message = "El correo no puede superar 150 caracteres.")
    private String correo;

    @Pattern(regexp = "^[0-9]{7,12}$", message = "Escriba solo números (de 7 a 12 dígitos).")
    private String telefono;

    private Integer campusId;

    private Integer unidadAdministrativaId;

    private Integer unidadAcademicaId;
}
