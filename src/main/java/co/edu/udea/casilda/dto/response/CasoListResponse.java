package co.edu.udea.casilda.dto.response;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import java.time.Instant;
import java.util.List;

/**
 * DTO Response para listado de casos paginados
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CasoListResponse {

    private Long id;
    private String codigo;
    private Long solicitudId;
    private Long citaId;
    private long cantidadAtenciones;

    // Datos de la persona atendida (víctima / solicitante / remitente)
    private String nombreSolicitante;
    private String tipoDocumento;
    private String documento;
    private String primerNombre;
    private String segundoNombre;
    private String primerApellido;
    private String segundoApellido;
    private String fechaNacimiento;
    private String sexo;
    private String etnia;
    private String orientacionSexual;
    private String eps;
    private String regimenSalud;
    private String departamentoNacimiento;
    private String ciudadNacimiento;
    private String departamentoResidencia;
    private String ciudadResidencia;
    private String direccionResidencia;

    // Datos del caso
    private String fechaCaso;
    private Instant fechaCierre;
    private String estadoCaso;
    private String tipoSolicitud;
    private String unidadAdministrativa;
    private String profesional;
    private String tipoAsignacion;
    /** Calculado; nulo mientras no se pueda determinar. */
    private String grupoAtencion;

    /** Verdadero si el grupo lo asignó una persona y no el cálculo. */
    private Boolean grupoAtencionManual;
    private String unidadAcademica;
    private String campus;
    private String identidadGenero;
    private Integer idActividadMisional;
    private String formaOcurrencia;
    private String ambitoOcurrencia;
    private String ambitoOcurrenciaOtro;
    private List<PresuntoAgresorCasoResponse> agresores;

    // Datos de contacto
    private String celular;
    private String telefonoAlterno;
    private String correoInstitucional;
    private String correoPersonal;
}
