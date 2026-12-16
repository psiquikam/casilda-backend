package co.edu.udea.casilda.service.uad;

import co.edu.udea.casilda.dto.request.uad.ExpedienteRequest;
import co.edu.udea.casilda.dto.request.uad.RegistrarActuacionesRequest;
import co.edu.udea.casilda.dto.request.uad.RemisionCompetenciaCasoRequest;
import co.edu.udea.casilda.dto.request.uad.TrasladoRequest;
import co.edu.udea.casilda.dto.response.uad.UadResponses;
import co.edu.udea.casilda.exception.UadException;
import co.edu.udea.casilda.model.entity.uad.UadCaso;
import co.edu.udea.casilda.model.entity.uad.UadEvento;
import co.edu.udea.casilda.model.enums.uad.CodigoActuacion;
import co.edu.udea.casilda.model.enums.uad.EquipoUad;
import co.edu.udea.casilda.model.enums.uad.EstadoGestionUad;
import co.edu.udea.casilda.model.enums.uad.FaseUad;
import co.edu.udea.casilda.model.enums.uad.TipoEventoUad;
import co.edu.udea.casilda.model.enums.uad.VinculacionInvestigado;
import co.edu.udea.casilda.repository.uad.UadCasoRepository;
import co.edu.udea.casilda.repository.uad.UadEventoRepository;
import co.edu.udea.casilda.repository.uad.UadNoticiaRepository;
import co.edu.udea.casilda.repository.uad.UadRemisionRutaRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Reglas de visibilidad, fase y concurrencia de {@link UadCasoService}, con repositorios simulados. */
class UadCasoServiceTest {

    private static final UadUsuarioActual.Actor EQUIPO_3 = new UadUsuarioActual.Actor("e3@udea.edu.co", "Profesional E3", List.of(EquipoUad.EQUIPO_3), false);
    private static final UadUsuarioActual.Actor EQUIPO_4 = new UadUsuarioActual.Actor("e4@udea.edu.co", "Profesional E4", List.of(EquipoUad.EQUIPO_4), false);

    private UadCasoRepository casos;
    private UadEventoRepository eventos;
    private UadUsuarioActual usuario;
    private UadCatalogoService catalogos;
    private EntityManager entityManager;
    private UadRemisionRutaRepository remisionesRuta;
    private UadCasoService service;

    /** El usuario simulado actúa como {@code actor} en lectura y escritura. */
    private void actua(final UadUsuarioActual.Actor actor) {
        when(usuario.actual()).thenReturn(actor);
        when(usuario.paraLectura()).thenReturn(actor);
        when(usuario.conEquipo()).thenReturn(actor);
    }

    @BeforeEach
    void setUp() {
        casos = mock(UadCasoRepository.class);
        eventos = mock(UadEventoRepository.class);
        usuario = mock(UadUsuarioActual.class);
        catalogos = mock(UadCatalogoService.class);
        entityManager = mock(EntityManager.class);
        final UadNoticiaRepository noticias = mock(UadNoticiaRepository.class);
        when(noticias.findByCasoUadIdInOrderByFechaRecepcionAsc(any())).thenReturn(List.of());
        when(casos.saveAndFlush(any())).thenAnswer(i -> {
            final UadCaso c = i.getArgument(0);
            c.setVersion(c.getVersion() + 1);
            return c;
        });
        final AtomicLong ids = new AtomicLong();
        when(eventos.save(any())).thenAnswer(i -> {
            final UadEvento e = i.getArgument(0);
            e.setId(ids.incrementAndGet());
            return e;
        });
        when(catalogos.existe(any(), anyString())).thenReturn(true);
        when(catalogos.nombreDe(any(), anyString())).thenAnswer(i -> i.getArgument(1));
        remisionesRuta = mock(UadRemisionRutaRepository.class);
        when(remisionesRuta.findByCasoUadIdOrderByFechaAsc(any())).thenReturn(List.of());
        service = new UadCasoService(casos, noticias, eventos, usuario, catalogos, new UadNoticiaMapper(), entityManager, remisionesRuta);
    }

    /** Caso de un docente (instruye Equipo 3, decide Equipo 4) en instrucción. */
    private UadCaso casoDocente() {
        final UadCaso c = new UadCaso();
        c.setId(UUID.randomUUID());
        c.setCasoId("CAS-PRUEBA0001");
        c.setVinculacionInvestigado(VinculacionInvestigado.DOCENTE_CATEDRA);
        c.setFechaAdmision(Instant.parse("2026-11-10T15:00:00Z"));
        c.setFaseActual(FaseUad.INSTRUCCION);
        c.setEquipoResponsable(EquipoUad.EQUIPO_3);
        c.setEstadoGestion(EstadoGestionUad.ACTIVA);
        c.setVersion(3L);
        when(casos.findById(c.getId())).thenReturn(Optional.of(c));
        return c;
    }

    @Test
    void otroEquipoRecibe404() {
        final UadCaso c = casoDocente();
        actua(EQUIPO_4);
        final UadException ex = assertThrows(UadException.class, () -> service.obtener(c.getId()));
        assertEquals(HttpStatus.NOT_FOUND, ex.getStatus());
    }

    @Test
    void detalleIncluyeEquiposInstructorYDecisor() {
        final UadCaso c = casoDocente();
        actua(EQUIPO_3);
        final UadResponses.CasoUadDetalle d = service.obtener(c.getId());
        assertEquals(EquipoUad.EQUIPO_3, d.equipoInstructor());
        assertEquals(EquipoUad.EQUIPO_4, d.equipoDecisor());
    }

    @Test
    void actuacionOrdinariaRegistraEventoYSubeVersionSinCambiarFase() {
        final UadCaso c = casoDocente();
        actua(EQUIPO_3);
        final UadResponses.ResultadoAccionCaso r = service.registrarActuaciones(c.getId(),
                new RegistrarActuacionesRequest(List.of(CodigoActuacion.PLIEGO_CARGOS, CodigoActuacion.PRACTICA_PRUEBAS), " ", 3L));
        assertEquals(2, r.eventos().size());
        assertEquals(TipoEventoUad.ACTUACION, r.eventos().get(0).tipo());
        assertNull(r.eventos().get(0).observaciones());
        assertEquals(FaseUad.INSTRUCCION, r.caso().faseActual());
        verify(entityManager).lock(c, LockModeType.PESSIMISTIC_FORCE_INCREMENT);
    }

    @Test
    void actuacionDeOtraFaseOPermanenteRespondeActuacionNoDisponible() {
        final UadCaso c = casoDocente();
        actua(EQUIPO_3);
        final UadException fallo = assertThrows(UadException.class, () -> service.registrarActuaciones(c.getId(),
                new RegistrarActuacionesRequest(List.of(CodigoActuacion.FALLO), null, 3L)));
        assertEquals("ACTUACION_NO_DISPONIBLE", fallo.getCodigo());
        final UadException permanente = assertThrows(UadException.class, () -> service.registrarActuaciones(c.getId(),
                new RegistrarActuacionesRequest(List.of(CodigoActuacion.PRACTICA_PRUEBAS, CodigoActuacion.FINALIZAR_INSTRUCCION), null, 3L)));
        assertEquals("ACTUACION_NO_DISPONIBLE", permanente.getCodigo());
        verify(eventos, never()).save(any());
    }

    @Test
    void versionDistintaResponde409() {
        final UadCaso c = casoDocente();
        actua(EQUIPO_3);
        final UadException ex = assertThrows(UadException.class, () -> service.registrarActuaciones(c.getId(),
                new RegistrarActuacionesRequest(List.of(CodigoActuacion.PLIEGO_CARGOS), null, 2L)));
        assertEquals("CONFLICTO_VERSION", ex.getCodigo());
    }

    @Test
    void trasladoPasaAlDecisorYElInstructorDejaDeVerlo() {
        final UadCaso c = casoDocente();
        actua(EQUIPO_3);
        final UadResponses.ResultadoAccionCaso r = service.finalizarInstruccion(c.getId(), new TrasladoRequest(true, null, 3L));
        assertFalse(r.visibleParaUsuario());
        assertNull(r.caso());
        assertEquals(FaseUad.DECISION, c.getFaseActual());
        assertEquals(EquipoUad.EQUIPO_4, c.getEquipoResponsable());
        assertNotNull(c.getFechaUltimoTraslado());
        // El evento queda firmado por el equipo que actuó y en la fase en que actuó.
        final UadResponses.EventoHistorial e = r.eventos().get(0);
        assertEquals(TipoEventoUad.TRASLADO_FASE, e.tipo());
        assertEquals(EquipoUad.EQUIPO_3, e.equipo());
        assertEquals(FaseUad.INSTRUCCION, e.fase());
        // Sin víctima identificada no hay a quién notificar.
        assertEquals("NO_APLICA", r.notificaciones().get(0).estado());
    }

    @Test
    void trasladoSinConfirmacionOFueraDeInstruccion() {
        final UadCaso c = casoDocente();
        actua(EQUIPO_3);
        final UadException sinConfirmar = assertThrows(UadException.class,
                () -> service.finalizarInstruccion(c.getId(), new TrasladoRequest(false, null, 3L)));
        assertTrue(sinConfirmar.getValidationErrors().containsKey("confirmaTraslado"));

        c.setFaseActual(FaseUad.DECISION);
        c.setEquipoResponsable(EquipoUad.EQUIPO_4);
        actua(EQUIPO_4);
        final UadException enDecision = assertThrows(UadException.class,
                () -> service.finalizarInstruccion(c.getId(), new TrasladoRequest(true, null, 3L)));
        assertEquals("FASE_NO_PERMITE", enDecision.getCodigo());
    }

    @Test
    void remisionFinalizaLaGestionYBloqueaNuevasAcciones() {
        final UadCaso c = casoDocente();
        actua(EQUIPO_3);
        final UadResponses.ResultadoAccionCaso r = service.remitirPorCompetencia(c.getId(),
                new RemisionCompetenciaCasoRequest("FISCALIA", LocalDate.now(UadNoticiaService.BOGOTA), null, 3L));
        assertEquals(EstadoGestionUad.FINALIZADA, r.caso().estadoGestion());
        assertEquals("REMITIDA_POR_COMPETENCIA", r.caso().motivoFinGestion());
        // El caso sigue visible (historial), pero no admite más acciones.
        final UadException ex = assertThrows(UadException.class, () -> service.registrarActuaciones(c.getId(),
                new RegistrarActuacionesRequest(List.of(CodigoActuacion.PLIEGO_CARGOS), null, c.getVersion())));
        assertEquals("CASO_NO_ACTIVO", ex.getCodigo());
    }

    @Test
    void remisionConFechaFuturaOEntidadDesconocida() {
        final UadCaso c = casoDocente();
        actua(EQUIPO_3);
        when(catalogos.existe(any(), eq("NO_EXISTE"))).thenReturn(false);
        final UadException ex = assertThrows(UadException.class, () -> service.remitirPorCompetencia(c.getId(),
                new RemisionCompetenciaCasoRequest("NO_EXISTE", LocalDate.now(UadNoticiaService.BOGOTA).plusDays(1), null, 3L)));
        assertTrue(ex.getValidationErrors().containsKey("entidadDestinatariaCodigo"));
        assertTrue(ex.getValidationErrors().containsKey("fechaRemision"));
        assertEquals(EstadoGestionUad.ACTIVA, c.getEstadoGestion());
    }

    @Test
    void expedienteGuardaValorAnteriorYRechazaElMismo() {
        final UadCaso c = casoDocente();
        c.setExpedienteUad("UAD-2026-0001");
        actua(EQUIPO_3);
        final UadResponses.ResultadoAccionCaso r = service.registrarExpediente(c.getId(), new ExpedienteRequest(" UAD-2026-0002 ", 3L));
        assertEquals("UAD-2026-0002", r.caso().expedienteUad());
        assertEquals("UAD-2026-0001", r.eventos().get(0).estadoAnterior());
        assertEquals("UAD-2026-0002", r.eventos().get(0).estadoNuevo());

        final UadException mismo = assertThrows(UadException.class,
                () -> service.registrarExpediente(c.getId(), new ExpedienteRequest("UAD-2026-0002", c.getVersion())));
        assertTrue(mismo.getValidationErrors().containsKey("expedienteUad"));
    }

    // ------------------------------------------------------------------ entrega 4

    private static final UadUsuarioActual.Actor ADMIN = new UadUsuarioActual.Actor(
            "admin@udea.edu.co", "Admin", List.of(EquipoUad.EQUIPO_3, EquipoUad.EQUIPO_4), false, true);
    private static final UadUsuarioActual.Actor COORD = new UadUsuarioActual.Actor("coord@udea.edu.co", "Coordinación", List.of(), true, false);

    private co.edu.udea.casilda.dto.request.uad.RemisionRutaRequest ruta(final String motivo, final long version) {
        return new co.edu.udea.casilda.dto.request.uad.RemisionRutaRequest(co.edu.udea.casilda.model.enums.uad.ActorRuta.LINEA_ALMA, motivo, version);
    }

    @Test
    void remisionARutaMantieneLaGestionActivaYRegistraEventoYNotificacion() {
        final UadCaso c = casoDocente();
        actua(EQUIPO_3);
        final UadResponses.ResultadoAccionCaso r = service.remitirARuta(c.getId(), ruta("  Requiere acompañamiento psicosocial.  ", 3L));
        assertEquals(EstadoGestionUad.ACTIVA, c.getEstadoGestion());
        assertEquals(FaseUad.INSTRUCCION, c.getFaseActual());
        assertEquals(TipoEventoUad.REMISION_RUTA, r.eventos().get(0).tipo());
        assertEquals("Requiere acompañamiento psicosocial.", r.eventos().get(0).observaciones());
        assertEquals("REMISION_INTERNA", r.notificaciones().get(0).evento());
        assertEquals("ACTOR_DESTINO", r.notificaciones().get(0).destinatario());
        assertEquals("PENDIENTE", r.notificaciones().get(0).estado());
        verify(entityManager).lock(c, LockModeType.PESSIMISTIC_FORCE_INCREMENT);
        final org.mockito.ArgumentCaptor<co.edu.udea.casilda.model.entity.uad.UadRemisionRuta> guardada =
                org.mockito.ArgumentCaptor.forClass(co.edu.udea.casilda.model.entity.uad.UadRemisionRuta.class);
        verify(remisionesRuta).save(guardada.capture());
        assertEquals("CAS-PRUEBA0001", guardada.getValue().getCasoId());
        assertEquals(EquipoUad.EQUIPO_3, guardada.getValue().getEquipo());
        assertEquals("PENDIENTE_RECEPCION", guardada.getValue().getEstadoRecepcion());
    }

    @Test
    void remisionARutaValidaMotivoEstadoYVersion() {
        final UadCaso c = casoDocente();
        actua(EQUIPO_3);
        final UadException corto = assertThrows(UadException.class, () -> service.remitirARuta(c.getId(), ruta("   corto    ", 3L)));
        assertEquals("VALIDACION", corto.getCodigo());
        assertTrue(corto.getValidationErrors().containsKey("motivo"));
        assertEquals("CONFLICTO_VERSION",
                assertThrows(UadException.class, () -> service.remitirARuta(c.getId(), ruta("Motivo suficiente para remitir.", 2L))).getCodigo());
        c.setEstadoGestion(EstadoGestionUad.FINALIZADA);
        assertEquals("CASO_NO_ACTIVO",
                assertThrows(UadException.class, () -> service.remitirARuta(c.getId(), ruta("Motivo suficiente para remitir.", 3L))).getCodigo());
        verify(remisionesRuta, never()).save(any());
    }

    @Test
    void coordinacionLeeCasosDeCualquierEquipoPeroNoGestiona() {
        final UadCaso c = casoDocente();
        actua(COORD);
        assertEquals(c.getId().toString(), service.obtener(c.getId()).casoUadId());
        assertTrue(service.catalogoActuaciones(c.getId()).stream().noneMatch(UadResponses.ActuacionDisponible::ejecutable));
        // Si llegara a escribir (equipo + coordinación sin ese equipo), el servicio responde 403 SIN_PERMISO.
        final UadUsuarioActual.Actor coordE4 = new UadUsuarioActual.Actor("x@udea.edu.co", "X", List.of(EquipoUad.EQUIPO_4), true, false);
        actua(coordE4);
        final UadException e = assertThrows(UadException.class, () -> service.remitirARuta(c.getId(), ruta("Motivo suficiente para remitir.", 3L)));
        assertEquals(HttpStatus.FORBIDDEN, e.getStatus());
        assertEquals("SIN_PERMISO", e.getCodigo());
    }

    @Test
    void catalogoDelEquipoHabilitaLaRemisionARuta() {
        final UadCaso c = casoDocente();
        actua(EQUIPO_3);
        final UadResponses.ActuacionDisponible rutaDisponible = service.catalogoActuaciones(c.getId()).stream()
                .filter(a -> a.codigo() == CodigoActuacion.REMISION_RUTA).findFirst().orElseThrow();
        assertTrue(rutaDisponible.ejecutable());
        assertFalse(rutaDisponible.pendienteValidacion());
    }

    @Test
    void listadoConLecturaGlobalFiltraPorEstadoDeGestionSinFiltrarEquipo() {
        final org.springframework.data.domain.Pageable p = org.springframework.data.domain.PageRequest.of(0, 10);
        when(casos.findByEstadoGestionIn(any(), any())).thenReturn(org.springframework.data.domain.Page.empty());
        actua(ADMIN);
        service.listar(null, co.edu.udea.casilda.model.enums.uad.FiltroEstadoGestion.FINALIZADA, p);
        verify(casos).findByEstadoGestionIn(java.util.EnumSet.of(EstadoGestionUad.FINALIZADA), p);
        actua(COORD);
        service.listar(null, null, p);
        verify(casos).findByEstadoGestionIn(java.util.EnumSet.of(EstadoGestionUad.ACTIVA), p);
        // Un equipo ignora el filtro: su bandeja activa.
        when(casos.findByEstadoGestionAndEquipoResponsableIn(any(), any(), any())).thenReturn(org.springframework.data.domain.Page.empty());
        actua(EQUIPO_3);
        service.listar(null, co.edu.udea.casilda.model.enums.uad.FiltroEstadoGestion.TODAS, p);
        verify(casos).findByEstadoGestionAndEquipoResponsableIn(EstadoGestionUad.ACTIVA, List.of(EquipoUad.EQUIPO_3), p);
    }

    @Test
    void remisionPorCompetenciaQuedaEstructuradaEnElDetalle() {
        final UadCaso c = casoDocente();
        actua(ADMIN);
        final LocalDate hoy = LocalDate.now(UadNoticiaService.BOGOTA);
        final UadResponses.ResultadoAccionCaso r = service.remitirPorCompetencia(c.getId(),
                new RemisionCompetenciaCasoRequest("FISCALIA", hoy, "No es de la UAD.", 3L));
        // ADMIN sigue viendo el caso finalizado (lectura global).
        assertTrue(r.visibleParaUsuario());
        final UadResponses.RemisionCaso remision = r.caso().remision();
        assertEquals("FISCALIA", remision.entidadDestinatariaCodigo());
        assertEquals(hoy, remision.fechaRemision());
        assertEquals("No es de la UAD.", remision.justificacion());
        assertEquals(EquipoUad.EQUIPO_3, remision.equipo());
        assertEquals("Admin", remision.profesional());
        assertTrue(r.caso().remisionesRuta().isEmpty());
    }
}
