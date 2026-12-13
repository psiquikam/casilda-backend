package co.edu.udea.casilda.dto.response.seguridad;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.OffsetDateTime;
import java.util.List;

/**
 * Ficha de una actuación de seguridad, con la forma de {@code RegistroSeguridad} del front. Cada catálogo
 * viaja como código y nombre legible; las fechas, en hora de Colombia.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class RegistroSeguridadResponse {
    private Long id;
    private String consecutivo;
    private Long version;
    private String tipoRegistro;
    private String tipoRegistroNombre;
    private String canalRecepcion;
    private String canalRecepcionNombre;
    private String estado;
    private String estadoNombre;
    private String origen;
    private OffsetDateTime fechaReporte;
    private OffsetDateTime fechaHoraHechos;
    private Integer campusId;
    private String campusNombre;
    private String lugarHechos;
    private String descripcionHechos;
    private String rolPersona;
    private String rolPersonaNombre;
    private PersonaSeguridadResponse persona;
    private Reportante reportante;
    private Consentimiento consentimientoRutaVioleta;
    private Contrapartes contrapartes;
    private Actuacion actuacion;
    private List<EvidenciaSeguridadResponse> evidencias;
    private String observacionesCentral;
    /** Observaciones del analista y de la Central, en orden cronológico. */
    private List<Observacion> observaciones;
    private ClasificacionVbg clasificacionVbg;

    // Vinculación a un caso (o motivo del cierre como actuación independiente).
    private Long idCaso;
    private String codigoCaso;
    private String criterioVinculacion;
    private OffsetDateTime fechaVinculacion;
    private String usuarioVinculacion;

    /** Solicitud radicada al Equipo de Atención con {@code crear-caso}; el caso lo abre ese equipo. */
    private Long idSolicitud;
    private String codigoSolicitud;

    private boolean solicitaSubsanacion;
    private String motivoSubsanacion;
    private OffsetDateTime fechaSubsanacion;

    private OffsetDateTime fechaCreacion;
    private String usuarioCreacion;
    private OffsetDateTime fechaModificacion;
    private String usuarioModificacion;

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class Reportante {
        private String cedula;
        private String nombre;
        private String cargo;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class Consentimiento {
        private boolean lecturaConsentimiento;
        private boolean autorizaActivacionRuta;
        private String funcionarioLectura;
        private OffsetDateTime fechaHora;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class Contrapartes {
        private Contraparte victima;
        private Contraparte presuntoAgresor;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class Contraparte {
        private Boolean encontradaEnLugar;
        private Boolean datosCapturados;
        private PersonaSeguridadResponse persona;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class Actuacion {
        private String descripcion;
        private String acompanamientoPreventivo;
        private String apoyoAdicional;
        private String informoCentral;
        private Boolean tieneEvidencias;
        private List<String> tiposEvidencia;
        private String camaras;
        /** Nombres de los archivos adjuntos (el detalle está en {@code evidencias}). */
        private List<String> archivos;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class Observacion {
        private Long id;
        private OffsetDateTime fecha;
        private String autor;
        private String origen;
        private String texto;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class ClasificacionVbg {
        private boolean esVbg;
        private List<String> categorias;
    }
}
