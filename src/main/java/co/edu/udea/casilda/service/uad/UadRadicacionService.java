package co.edu.udea.casilda.service.uad;

import co.edu.udea.casilda.dto.request.uad.RadicacionNdaRequest;
import co.edu.udea.casilda.dto.response.uad.UadResponses;
import co.edu.udea.casilda.model.entity.Atencion;
import co.edu.udea.casilda.model.entity.PresuntoAgresor;
import co.edu.udea.casilda.model.entity.ReporteCaso;
import co.edu.udea.casilda.model.entity.RutaActivacion;
import co.edu.udea.casilda.model.entity.SolicitudAtencion;
import co.edu.udea.casilda.model.entity.uad.UadEvento;
import co.edu.udea.casilda.model.entity.uad.UadNoticia;
import co.edu.udea.casilda.model.enums.uad.ActorRuta;
import co.edu.udea.casilda.model.enums.uad.EstadoNoticia;
import co.edu.udea.casilda.model.enums.uad.TipoEventoUad;
import co.edu.udea.casilda.model.enums.uad.TipoNoticia;
import co.edu.udea.casilda.model.enums.uad.TipoOrigenNoticia;
import co.edu.udea.casilda.model.enums.uad.VinculacionInvestigado;
import co.edu.udea.casilda.repository.AtencionRepository;
import co.edu.udea.casilda.repository.ReporteCasoRepository;
import co.edu.udea.casilda.repository.RutaActivacionRepository;
import co.edu.udea.casilda.repository.SolicitudAtencionRepository;
import co.edu.udea.casilda.repository.uad.UadEventoRepository;
import co.edu.udea.casilda.repository.uad.UadNoticiaRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.time.Instant;
import java.util.Set;

/**
 * Entrada de noticias a la UAD.
 *
 * <ul>
 *   <li><strong>NDA</strong> (queja anónima, UAD-FOR-12): no lee el {@code SecurityContext} ni guarda IP,
 *       user-agent o autor. El controlador la invoca dentro de {@link UadSinIdentidad}, así que la auditoría
 *       de {@code Auditable} registra {@code ANONYMOUS} aunque llegue un token válido (UAD-NOT-04, UAD-SEG-06).</li>
 *   <li><strong>NDI</strong> desde {@code POST /reportes} (UAD-NOT-02/03): escucha
 *       {@link ReporteCasoRegistradoEvent} <em>después</em> del commit del reporte. Si la creación de la
 *       noticia falla, el reporte ya quedó guardado y el error se registra en el log: el reporte de la
 *       persona nunca se pierde por la UAD.</li>
 *   <li><strong>NDI</strong> desde Equipo de Atención (origen {@code REMISION_ACTOR}): al registrar una
 *       solicitud que autoriza remitir a la UAD, o al marcar la ruta {@code UAD_3_4} en los acuerdos de una
 *       atención. Una sola noticia por solicitud. PROVISIONAL (D-UAD-17).</li>
 * </ul>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class UadRadicacionService {

    /** Código de la ruta de activación UAD en el catálogo {@code rutaactivacion}. */
    public static final String RUTA_UAD = "UAD_3_4";

    private final UadNoticiaRepository noticiaRepository;
    private final UadEventoRepository eventoRepository;
    private final ReporteCasoRepository reporteCasoRepository;
    private final UadConsecutivoService consecutivos;
    private final SolicitudAtencionRepository solicitudRepository;
    private final AtencionRepository atencionRepository;
    private final RutaActivacionRepository rutaActivacionRepository;

    /** Evento que publica {@code ReporteCasoService} al guardar un reporte. */
    public record ReporteCasoRegistradoEvent(Long reporteCasoId) {
    }

    /** Evento de una solicitud de Equipo de Atención que autoriza remitir a la UAD. */
    public record SolicitudRemitidaUadEvent(Long solicitudId) {
    }

    /** Evento de los acuerdos de una atención, con las rutas de activación marcadas. */
    public record RutasAtencionRegistradasEvent(Long atencionId, Set<Integer> idsRutaActivacion) {
    }

    /** Evento de una remisión de Seguridad a la UAD, con los datos ya leídos de la actuación. */
    public record RemisionSeguridadUadEvent(Long remisionId, String casoId, String hechos, String lugar,
                                            String presunto, VinculacionInvestigado vinculacion) {
    }

    @Transactional
    public UadResponses.RadicacionNda radicarNda(final RadicacionNdaRequest cuerpo) {
        final UadNoticia n = new UadNoticia();
        n.setTipo(TipoNoticia.NDA);
        n.setConsecutivo(consecutivos.siguiente(TipoNoticia.NDA));
        n.setOrigenTipo(TipoOrigenNoticia.FORMULARIO_ANONIMO);
        n.setFechaRecepcion(Instant.now());
        n.setEstado(EstadoNoticia.RECIBIDA);
        n.setVinculacionDeclarada(cuerpo.vinculacionDeclarada());
        n.setDescripcionHechos(cuerpo.descripcionHechos().trim());
        n.setLugarOcurrencia(texto(cuerpo.lugarOcurrencia()));
        n.setPresuntoResponsable(texto(cuerpo.presuntoResponsable()));
        noticiaRepository.save(n);
        // Evento sin profesional ni equipo: nadie queda asociado a la radicación anónima.
        registrar(n, "Se registró la noticia " + n.getConsecutivo() + " (formulario de queja anónima).");
        return new UadResponses.RadicacionNda(n.getConsecutivo(), n.getFechaRecepcion());
    }

    /**
     * Crea la NDI de un reporte dirigido a la UAD. PROVISIONAL (D-UAD-17): aplica si la ruta es
     * {@code UAD_3_4} o si la persona autorizó remitir a la UAD ({@code agresorRemitirUad}). Idempotente.
     */
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void alRegistrarReporte(final ReporteCasoRegistradoEvent evento) {
        try {
            reporteCasoRepository.findById(evento.reporteCasoId()).ifPresent(this::crearNdiSiCorresponde);
        } catch (RuntimeException ex) {
            log.error("UAD: no se pudo crear la NDI del reporte {}; el reporte quedó guardado", evento.reporteCasoId(), ex);
        }
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void alRemitirSolicitud(final SolicitudRemitidaUadEvent evento) {
        try {
            solicitudRepository.findById(evento.solicitudId()).ifPresent(s -> crearNdiDeSolicitud(s, null));
        } catch (RuntimeException ex) {
            log.error("UAD: no se pudo crear la NDI de la solicitud {}; la solicitud quedó guardada",
                    evento.solicitudId(), ex);
        }
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void alRegistrarRutas(final RutasAtencionRegistradasEvent evento) {
        try {
            final boolean rutaUad = rutaActivacionRepository.findAllById(evento.idsRutaActivacion()).stream()
                    .map(RutaActivacion::getCodigo).anyMatch(RUTA_UAD::equalsIgnoreCase);
            if (!rutaUad) return;
            atencionRepository.findById(evento.atencionId()).ifPresent(this::crearNdiDeAtencion);
        } catch (RuntimeException ex) {
            log.error("UAD: no se pudo crear la NDI de la atención {}; los acuerdos quedaron guardados",
                    evento.atencionId(), ex);
        }
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void alRemitirDesdeSeguridad(final RemisionSeguridadUadEvent e) {
        try {
            final String referencia = "SPYB-REM-" + e.remisionId();
            if (noticiaRepository.findByReferenciaOrigen(referencia).isPresent()) return;
            final UadNoticia n = new UadNoticia();
            n.setTipo(TipoNoticia.NDI);
            n.setConsecutivo(consecutivos.siguiente(TipoNoticia.NDI));
            n.setOrigenTipo(TipoOrigenNoticia.REMISION_ACTOR);
            n.setActorRemitente(ActorRuta.SEGURIDAD);
            n.setReferenciaOrigen(referencia);
            n.setCasoId(e.casoId());
            n.setFechaRecepcion(Instant.now());
            n.setEstado(UadCompetencia.esDeterminada(e.vinculacion())
                    ? EstadoNoticia.RECIBIDA : EstadoNoticia.PENDIENTE_CLASIFICACION);
            n.setVinculacionDeclarada(e.vinculacion());
            n.setDescripcionHechos(e.hechos());
            n.setLugarOcurrencia(texto(e.lugar()));
            n.setPresuntoResponsable(texto(e.presunto()));
            noticiaRepository.save(n);
            registrar(n, "Se registró la noticia " + n.getConsecutivo() + " por remisión de Seguridad.");
        } catch (RuntimeException ex) {
            log.error("UAD: no se pudo crear la NDI de la remisión de Seguridad {}; la remisión quedó guardada",
                    e.remisionId(), ex);
        }
    }

    private void crearNdiDeAtencion(final Atencion atencion) {
        final var caso = atencion.getCaso();
        final var cita = caso == null ? null : caso.getCita();
        if (cita == null || cita.getSolicitudAtencion() == null) {
            log.warn("UAD: la atención {} no tiene solicitud de origen; no se creó la NDI", atencion.getId());
            return;
        }
        crearNdiDeSolicitud(cita.getSolicitudAtencion(), caso.getCodigo());
    }

    void crearNdiDeSolicitud(final SolicitudAtencion s, final String casoId) {
        final String referencia = "EA-SOL-" + s.getId();
        final var existente = noticiaRepository.findByReferenciaOrigen(referencia);
        if (existente.isPresent()) {
            // La solicitud ya estaba remitida: solo se completa el caso si aún no lo tenía.
            if (existente.get().getCasoId() == null && casoId != null) existente.get().setCasoId(casoId);
            return;
        }
        final PresuntoAgresor agresor = s.getPresuntoAgresor();
        final VinculacionInvestigado vinculacion = UadMapeoVinculacion.desdeVinculoUdeA(
                agresor == null ? null : agresor.getVinculoUdeA());
        final UadNoticia n = new UadNoticia();
        n.setTipo(TipoNoticia.NDI);
        n.setConsecutivo(consecutivos.siguiente(TipoNoticia.NDI));
        n.setOrigenTipo(TipoOrigenNoticia.REMISION_ACTOR);
        n.setActorRemitente(ActorRuta.EQUIPO_ATENCION);
        n.setReferenciaOrigen(referencia);
        n.setCasoId(casoId);
        n.setFechaRecepcion(Instant.now());
        n.setEstado(UadCompetencia.esDeterminada(vinculacion) ? EstadoNoticia.RECIBIDA : EstadoNoticia.PENDIENTE_CLASIFICACION);
        n.setVinculacionDeclarada(vinculacion);
        final String hechos = texto(s.getDescripcionHechos());
        n.setDescripcionHechos(hechos == null ? "Remisión de Equipo de Atención sin descripción de los hechos." : hechos);
        n.setLugarOcurrencia(texto(s.getLugarOcurrencia()));
        n.setPresuntoResponsable(presunto(agresor));
        noticiaRepository.save(n);
        registrar(n, "Se registró la noticia " + n.getConsecutivo() + " por remisión de Equipo de Atención.");
        log.info("UAD: NDI {} creada desde la solicitud {}", n.getConsecutivo(), s.getId());
    }

    private static String presunto(final PresuntoAgresor a) {
        if (a == null) return null;
        String nombre = UadNoticiaMapper.unir(a.getPrimerNombre(), a.getSegundoNombre(), a.getPrimerApellido(),
                a.getSegundoApellido());
        if (nombre == null) nombre = texto(a.getNombre());
        return nombre == null || nombre.length() <= 300 ? nombre : nombre.substring(0, 300);
    }

    void crearNdiSiCorresponde(final ReporteCaso r) {
        final boolean rutaUad = r.getRutaActivacion() != null && RUTA_UAD.equalsIgnoreCase(r.getRutaActivacion().getCodigo());
        if (!rutaUad && !Boolean.TRUE.equals(r.getAgresorRemitirUad())) return;
        if (noticiaRepository.findByReporteCasoId(r.getId()).isPresent()) return;

        final VinculacionInvestigado vinculacion = UadMapeoVinculacion.desdeVinculoUdeA(
                r.getAgresorVinculoUdeA());
        final UadNoticia n = new UadNoticia();
        n.setTipo(TipoNoticia.NDI);
        n.setConsecutivo(consecutivos.siguiente(TipoNoticia.NDI));
        n.setOrigenTipo(TipoOrigenNoticia.FORMULARIO_WEB_CASILDA);
        n.setFechaRecepcion(r.getFechaRegistro() == null ? Instant.now() : r.getFechaRegistro());
        n.setEstado(UadCompetencia.esDeterminada(vinculacion) ? EstadoNoticia.RECIBIDA : EstadoNoticia.PENDIENTE_CLASIFICACION);
        n.setVinculacionDeclarada(vinculacion);
        n.setReporteCaso(r);
        n.setDescripcionHechos(r.getDescripcionHechos());
        n.setLugarOcurrencia(lugar(r));
        n.setPresuntoResponsable(presunto(r));
        noticiaRepository.save(n);
        registrar(n, "Se registró la noticia " + n.getConsecutivo() + " desde el formulario web Casilda.");
        log.info("UAD: NDI {} creada desde el reporte {}", n.getConsecutivo(), r.getId());
    }

    private void registrar(final UadNoticia n, final String descripcion) {
        final UadEvento e = new UadEvento();
        e.setNoticia(n);
        e.setTipo(TipoEventoUad.NOTICIA_RECIBIDA);
        e.setFecha(n.getFechaRecepcion());
        e.setDescripcion(descripcion);
        e.setEstadoNuevo(n.getEstado().name());
        eventoRepository.save(e);
    }

    private static String lugar(final ReporteCaso r) {
        if ("externo".equalsIgnoreCase(r.getTipoLugar())) return r.getLugarDetalleExterno();
        return UadNoticiaMapper.unir(r.getCampus() == null ? null : r.getCampus().getNombre(), r.getFacultad(), r.getBloque(), r.getEspacio());
    }

    private static String presunto(final ReporteCaso r) {
        final String nombre = UadNoticiaMapper.unir(r.getAgresorPrimerNombre(), r.getAgresorSegundoNombre(), r.getAgresorPrimerApellido(),
                r.getAgresorSegundoApellido());
        final String info = texto(r.getAgresorInformacionAdicional());
        final String completo = nombre == null ? info : (info == null ? nombre : nombre + ". " + info);
        return completo == null ? null : (completo.length() <= 300 ? completo : completo.substring(0, 300));
    }

    private static String texto(final String valor) {
        return valor == null || valor.isBlank() ? null : valor.trim();
    }
}
