package co.edu.udea.casilda.dto.request.seguridad;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

/**
 * Cuerpo de {@code POST /seguridad/registros}. Los catálogos viajan como código ({@code NOVEDAD},
 * {@code VICTIMA}...) y las fechas como ISO 8601 con zona; el servicio los valida y responde los errores por
 * campo. El usuario que registra se toma de la sesión, nunca de este cuerpo.
 */
@Data
public class CrearRegistroSeguridadRequest {

    @NotBlank(message = "Seleccione el tipo de registro.")
    private String tipoRegistroCodigo;

    @NotBlank(message = "Seleccione el canal de recepción.")
    private String canalRecepcionCodigo;

    /** ISO 8601 con zona, por ejemplo {@code 2026-11-13T10:15:00-05:00}. */
    private String fechaHoraHechos;

    private Integer campusId;

    @NotBlank(message = "Indique el lugar de los hechos.")
    @Size(max = 255, message = "El lugar de los hechos no puede superar 255 caracteres.")
    private String lugarHechos;

    @NotBlank(message = "Describa los hechos.")
    @Size(max = 10000, message = "La descripción no puede superar 10000 caracteres.")
    private String descripcionHechos;

    @NotBlank(message = "Seleccione el rol de la persona atendida.")
    private String rolPersonaCodigo;

    @NotNull(message = "Los datos de la persona atendida son obligatorios.")
    @Valid
    private Persona persona;

    @NotNull(message = "Los datos de quien reporta son obligatorios.")
    @Valid
    private Reportante reportante;

    @NotNull(message = "Indique si se leyó el consentimiento.")
    @Valid
    private Consentimiento consentimientoRutaVioleta;

    @Valid
    private Contrapartes contrapartes;

    @Valid
    private Actuacion actuacion;

    @Size(max = 4000, message = "Las observaciones no pueden superar 4000 caracteres.")
    private String observacionesCentral;

    @Data
    public static class Persona {
        private Integer tipoIdentificacionId;

        @Size(max = 50, message = "El documento no puede superar 50 caracteres.")
        private String numeroDocumento;

        @Size(max = 100, message = "Máximo 100 caracteres.")
        private String primerNombre;

        @Size(max = 100, message = "Máximo 100 caracteres.")
        private String segundoNombre;

        @Size(max = 100, message = "Máximo 100 caracteres.")
        private String primerApellido;

        @Size(max = 100, message = "Máximo 100 caracteres.")
        private String segundoApellido;

        @Size(max = 255, message = "El nombre no puede superar 255 caracteres.")
        private String nombreCompleto;

        @Size(max = 50, message = "El teléfono no puede superar 50 caracteres.")
        private String telefono;

        @Email(message = "Verifique que el correo tenga el formato nombre@dominio.com.")
        @Size(max = 150, message = "El correo no puede superar 150 caracteres.")
        private String correo;

        private Integer vinculoUdeAId;
    }

    @Data
    public static class Reportante {
        @NotBlank(message = "La cédula de quien reporta es obligatoria.")
        @Size(max = 50, message = "La cédula no puede superar 50 caracteres.")
        private String cedula;

        @NotBlank(message = "El nombre de quien reporta es obligatorio.")
        @Size(max = 255, message = "El nombre no puede superar 255 caracteres.")
        private String nombre;

        @Size(max = 100, message = "El cargo no puede superar 100 caracteres.")
        private String cargo;
    }

    @Data
    public static class Consentimiento {
        @NotNull(message = "Indique si se leyó el consentimiento.")
        private Boolean lecturaConsentimiento;

        @NotNull(message = "Indique si autoriza activar la Ruta Violeta.")
        private Boolean autorizaActivacionRuta;

        @Size(max = 255, message = "Máximo 255 caracteres.")
        private String funcionarioLectura;

        /** ISO 8601 con zona. Si se leyó y no viene, se usa la hora del servidor. */
        private String fechaHora;
    }

    @Data
    public static class Contrapartes {
        @Valid
        private Contraparte victima;

        @Valid
        private Contraparte presuntoAgresor;
    }

    @Data
    public static class Contraparte {
        private Boolean encontradaEnLugar;
        private Boolean datosCapturados;

        @Valid
        private Persona persona;
    }

    @Data
    public static class Actuacion {
        @Size(max = 10000, message = "La descripción no puede superar 10000 caracteres.")
        private String descripcion;

        private String acompanamientoPreventivo;
        private String apoyoAdicional;
        private String informoCentral;
        private Boolean tieneEvidencias;

        @Size(max = 10, message = "Seleccione máximo 10 tipos de evidencia.")
        private List<String> tiposEvidencia;

        private String camaras;

        /** Informativo: los archivos se cargan con {@code POST /seguridad/registros/{id}/evidencias}. */
        private List<String> archivos;
    }
}
