package co.edu.udea.casilda.dto.response.uad;

import co.edu.udea.casilda.model.enums.uad.AccionNoticia;
import co.edu.udea.casilda.model.enums.uad.ActorRuta;
import co.edu.udea.casilda.model.enums.uad.CapacidadUad;
import co.edu.udea.casilda.model.enums.uad.CodigoActuacion;
import co.edu.udea.casilda.model.enums.uad.EquipoUad;
import co.edu.udea.casilda.model.enums.uad.EstadoGestionUad;
import co.edu.udea.casilda.model.enums.uad.EstadoNoticia;
import co.edu.udea.casilda.model.enums.uad.FaseUad;
import co.edu.udea.casilda.model.enums.uad.TipoDecision;
import co.edu.udea.casilda.model.enums.uad.TipoEventoUad;
import co.edu.udea.casilda.model.enums.uad.TipoNoticia;
import co.edu.udea.casilda.model.enums.uad.TipoOrigenNoticia;
import co.edu.udea.casilda.model.enums.uad.VinculacionInvestigado;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/**
 * Respuestas del módulo UAD. Los nombres de campo replican {@code openapi-uad.yaml} (y
 * {@code uad-api.types.ts} del frontend): cambiar uno exige cambiar el contrato.
 */
public final class UadResponses {

    private UadResponses() {
    }

    public record ContextoUsuario(List<EquipoUad> equipos, boolean coordinacion, List<CapacidadUad> capacidades) {
    }

    public record Origen(TipoOrigenNoticia tipo, ActorRuta actorRemitente) {
    }

    public record DetalleExpandible(String telefono, String correo, String descripcionHechos) {
    }

    /** Siempre nulo por ahora: la detección de revisión simultánea está pendiente (D-UAD-31). */
    public record RevisionConcurrente(Instant desde, EquipoUad equipo) {
    }

    public record NoticiaResumen(
            String noticiaId,
            String consecutivo,
            TipoNoticia tipo,
            String casoId,
            Origen origen,
            Instant fechaRecepcion,
            EstadoNoticia estado,
            VinculacionInvestigado vinculacionDeclarada,
            boolean clasificada,
            Long version,
            RevisionConcurrente revisionConcurrente,
            DetalleExpandible detalleExpandible
    ) {
    }

    /**
     * {@code nombreCompleto} es el único dato de nombre que tiene el origen. Los campos separados se conservan
     * en la forma del contrato y van en {@code null} (entrega 4).
     */
    public record Reportante(
            String tipoSolicitud,
            String nombreCompleto,
            String primerNombre,
            String segundoNombre,
            String primerApellido,
            String segundoApellido,
            String tipoDocumento,
            String numeroDocumento,
            String celular,
            String correoInstitucional,
            String correoPersonal
    ) {
    }

    public record PersonaAfectada(String nombreCompleto, String vinculoUniversidad) {
    }

    public record Hechos(String descripcion, String lugarOcurrencia, String presuntoResponsable) {
    }

    public record EvidenciaMetadato(String evidenciaId, String nombreArchivo, String tipoMime, Long tamanoBytes, Instant fechaCarga) {
    }

    public record SolicitudInformacionVigente(
            String solicitudId,
            String tipoSolicitudCodigo,
            String informacionRequerida,
            Instant fechaSolicitud,
            LocalDate fechaLimite,
            boolean vencida,
            boolean respondida,
            String respuesta,
            Instant fechaRespuesta
    ) {
    }

    public record NoticiaDetalle(
            String noticiaId,
            String consecutivo,
            TipoNoticia tipo,
            String casoId,
            String expedienteUad,
            String casoUadId,
            Origen origen,
            Instant fechaRecepcion,
            EstadoNoticia estado,
            Long version,
            VinculacionInvestigado vinculacionDeclarada,
            VinculacionInvestigado vinculacionClasificada,
            List<EquipoUad> equiposCompetentes,
            Reportante reportante,
            PersonaAfectada personaAfectada,
            Hechos hechos,
            List<EvidenciaMetadato> evidencias,
            SolicitudInformacionVigente solicitudInformacion,
            RevisionConcurrente revisionConcurrente,
            List<AccionNoticia> accionesDisponibles,
            Map<AccionNoticia, String> motivosNoDisponible,
            DecisionRegistrada decision
    ) {
    }

    /**
     * Última decisión de la evaluación preliminar, con sus datos estructurados (P3). Los campos que no aplican al
     * {@code tipo} van en {@code null}. Nula si no hay decisión o si se registró antes de la entrega 4.
     */
    public record DecisionRegistrada(
            TipoDecision tipo,
            Instant fecha,
            String profesional,
            EquipoUad equipo,
            String observaciones,
            String causalCodigo,
            String causalNombre,
            String entidadDestinatariaCodigo,
            String entidadDestinatariaNombre,
            LocalDate fechaRemision,
            String justificacion
    ) {
    }

    /** Remisión por competencia del caso UAD (P3). */
    public record RemisionCaso(
            Instant fecha,
            String profesional,
            EquipoUad equipo,
            String entidadDestinatariaCodigo,
            String entidadDestinatariaNombre,
            LocalDate fechaRemision,
            String justificacion
    ) {
    }

    /** Remisión del caso a otro actor de la Ruta Violeta (P5). {@code estadoRecepcion}: hoy siempre PENDIENTE_RECEPCION. */
    public record RemisionRuta(
            String remisionRutaId,
            ActorRuta actorDestino,
            String motivo,
            Instant fecha,
            String profesional,
            EquipoUad equipo,
            FaseUad fase,
            String estadoRecepcion
    ) {
    }

    public record Clasificacion(boolean visibleParaUsuario, NoticiaDetalle noticia) {
    }

    public record CasoAsociado(String casoId, String actor, LocalDate fechaApertura, String estadoGestionActor) {
    }

    public record NotificacionEstado(String evento, String destinatario, String estado, String motivo) {
    }

    public record CasoUadResumen(
            String casoUadId,
            String casoId,
            String expedienteUad,
            List<String> consecutivosNoticia,
            String victimaNombre,
            VinculacionInvestigado vinculacionInvestigado,
            Instant fechaAdmision,
            FaseUad faseActual,
            EquipoUad equipoResponsable,
            EstadoGestionUad estadoGestion,
            Long version
    ) {
    }

    public record DecisionEvaluacion(NoticiaDetalle noticia, CasoUadResumen casoUad, List<NotificacionEstado> notificaciones) {
    }

    public record EventoHistorial(
            String eventoId,
            TipoEventoUad tipo,
            Instant fecha,
            String descripcion,
            String profesional,
            EquipoUad equipo,
            FaseUad fase,
            String estadoAnterior,
            String estadoNuevo,
            String observaciones
    ) {
    }

    /** Detalle para «Gestionar caso»: los campos de {@link CasoUadResumen} más los de la gestión. */
    public record CasoUadDetalle(
            String casoUadId,
            String casoId,
            String expedienteUad,
            List<String> consecutivosNoticia,
            String victimaNombre,
            VinculacionInvestigado vinculacionInvestigado,
            Instant fechaAdmision,
            FaseUad faseActual,
            EquipoUad equipoResponsable,
            EstadoGestionUad estadoGestion,
            Long version,
            String motivoFinGestion,
            Instant fechaUltimoTraslado,
            EquipoUad equipoInstructor,
            EquipoUad equipoDecisor,
            RemisionCaso remision,
            List<RemisionRuta> remisionesRuta
    ) {
    }

    public record ActuacionDisponible(
            CodigoActuacion codigo,
            String nombre,
            boolean permanente,
            boolean ejecutable,
            String motivoNoEjecutable,
            boolean pendienteValidacion
    ) {
    }

    /** {@code caso} es nulo cuando {@code visibleParaUsuario} es {@code false} (p. ej. tras el traslado). */
    public record ResultadoAccionCaso(
            boolean visibleParaUsuario,
            CasoUadDetalle caso,
            List<EventoHistorial> eventos,
            List<NotificacionEstado> notificaciones
    ) {
    }

    /** Solo consecutivo y fecha: nunca datos de quien envía la NDA. */
    /**
     * «Mis reportes»: lo mínimo que ve quien radicó. Sin notas, decisiones internas ni datos de otros actores.
     * {@code estado} va en lenguaje para la persona usuaria (PROVISIONAL, D-UAD-32).
     */
    public record MiReporteResumen(
            String codigo,
            String consecutivo,
            String actor,
            String estado,
            Instant fechaRegistro,
            Instant fechaUltimaActuacion,
            boolean solicitudPendiente
    ) {
    }

    public record MiReporteDetalle(
            String codigo,
            String consecutivo,
            String actor,
            String estado,
            Instant fechaRegistro,
            Instant fechaUltimaActuacion,
            boolean solicitudPendiente,
            SolicitudInformacionVigente solicitudInformacion
    ) {
    }

    public record RadicacionNda(String consecutivo, Instant fechaRecepcion) {
    }
}
