package co.edu.udea.casilda.dto.response.seguridad;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Datos de una persona tal como quedaron en el registro de seguridad.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class PersonaSeguridadResponse {
    private Integer tipoIdentificacionId;
    private String tipoIdentificacionNombre;
    private String numeroDocumento;
    private String primerNombre;
    private String segundoNombre;
    private String primerApellido;
    private String segundoApellido;
    private String nombreCompleto;
    private String telefono;
    private String correo;
    private Integer vinculoUdeAId;
    private String vinculoUdeANombre;
    /** {@code true} si el documento coincide con una persona ya registrada en CASILDA. */
    private boolean registradaEnCasilda;
}
