package co.edu.udea.casilda.service.uad;

import co.edu.udea.casilda.dto.request.uad.ClasificacionUadRequest;
import co.edu.udea.casilda.dto.request.uad.DecisionEvaluacionRequest;
import co.edu.udea.casilda.dto.response.uad.UadResponses;
import co.edu.udea.casilda.exception.UadException;
import co.edu.udea.casilda.model.entity.ReporteCaso;
import co.edu.udea.casilda.model.entity.uad.UadCaso;
import co.edu.udea.casilda.model.entity.uad.UadNoticia;
import co.edu.udea.casilda.model.enums.TipoReportanteEnum;
import co.edu.udea.casilda.model.enums.uad.AccionNoticia;
import co.edu.udea.casilda.model.enums.uad.EquipoUad;
import co.edu.udea.casilda.model.enums.uad.EstadoNoticia;
import co.edu.udea.casilda.model.enums.uad.FaseUad;
import co.edu.udea.casilda.model.enums.uad.ModoCaso;
import co.edu.udea.casilda.model.enums.uad.TipoDecision;
import co.edu.udea.casilda.model.enums.uad.TipoNoticia;
import co.edu.udea.casilda.model.enums.uad.TipoOrigenNoticia;
import co.edu.udea.casilda.model.enums.uad.VinculacionInvestigado;
import co.edu.udea.casilda.repository.CasoRepository;
import co.edu.udea.casilda.repository.EvidenciaReporteRepository;
import co.edu.udea.casilda.repository.uad.UadCasoRepository;
import co.edu.udea.casilda.repository.uad.UadEventoRepository;
import co.edu.udea.casilda.repository.uad.UadNoticiaRepository;
import co.edu.udea.casilda.repository.uad.UadSolicitudInformacionRepository;
import co.edu.udea.casilda.service.ReporteEvidenciaStorageService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Reglas de autorización y de dominio de {@link UadNoticiaService}, con repositorios simulados. */
class UadNoticiaServiceTest {

    private UadNoticiaRepository noticias;
    private UadCasoRepository casosUad;
    private CasoRepository casosAtencion;
    private UadUsuarioActual usuario;
    private UadCatalogoService catalogos;
    private UadNoticiaService service;

    private static final UadUsuarioActual.Actor EQUIPO_3 = new UadUsuarioActual.Actor("e3@udea.edu.co", "Profesional E3", List.of(EquipoUad.EQUIPO_3), false);
    private static final UadUsuarioActual.Actor EQUIPO_4 = new UadUsuarioActual.Actor("e4@udea.edu.co", "Profesional E4", List.of(EquipoUad.EQUIPO_4), false);

    /** El usuario simulado actúa como {@code actor} en lectura y escritura. */
    private void actua(final UadUsuarioActual.Actor actor) {
        when(usuario.actual()).thenReturn(actor);
        when(usuario.paraLectura()).thenReturn(actor);
        when(usuario.conEquipo()).thenReturn(actor);
    }

    @BeforeEach
    void setUp() {
        noticias = mock(UadNoticiaRepository.class);
        casosUad = mock(UadCasoRepository.class);
        casosAtencion = mock(CasoRepository.class);
        usuario = mock(UadUsuarioActual.class);
        catalogos = mock(UadCatalogoService.class);
        final UadSolicitudInformacionRepository solicitudes = mock(UadSolicitudInformacionRepository.class);
        when(solicitudes.findFirstByNoticiaIdOrderByFechaSolicitudDesc(any())).thenReturn(Optional.empty());
        when(noticias.saveAndFlush(any())).thenAnswer(i -> {
            final UadNoticia n = i.getArgument(0);
            n.setVersion(n.getVersion() + 1);
            return n;
        });
        when(casosUad.saveAndFlush(any())).thenAnswer(i -> {
            final UadCaso c = i.getArgument(0);
            c.setId(UUID.randomUUID());
            c.setVersion(0L);
            return c;
        });
        when(catalogos.existe(any(), anyString())).thenReturn(true);
        when(catalogos.nombreDe(any(), anyString())).thenAnswer(i -> i.getArgument(1));
        service = new UadNoticiaService(noticias, casosUad, mock(UadEventoRepository.class), solicitudes, casosAtencion,
                mock(EvidenciaReporteRepository.class), mock(ReporteEvidenciaStorageService.class), usuario, catalogos, new UadNoticiaMapper());
    }

    private UadNoticia ndi(final VinculacionInvestigado v, final TipoReportanteEnum tipoReportante) {
        final ReporteCaso r = new ReporteCaso();
        r.setId(10L);
        r.setNumeroDocumento("0000000141");
        r.setTipoReportante(tipoReportante);
        final UadNoticia n = new UadNoticia();
        n.setId(UUID.randomUUID());
        n.setConsecutivo("NDI-2026-000141");
        n.setTipo(TipoNoticia.NDI);
        n.setOrigenTipo(TipoOrigenNoticia.FORMULARIO_WEB_CASILDA);
        n.setFechaRecepcion(Instant.now());
        n.setEstado(EstadoNoticia.EN_EVALUACION_PRELIMINAR);
        n.setVersion(2L);
        n.setVinculacionDeclarada(v);
        n.setReporteCaso(r);
        n.setDescripcionHechos("Relato ficticio de prueba.");
        when(noticias.findById(n.getId())).thenReturn(Optional.of(n));
        return n;
    }

    private DecisionEvaluacionRequest continuar(final long version, final ModoCaso modo, final String vincular) {
        return new DecisionEvaluacionRequest(TipoDecision.CONTINUAR_TRAMITE, version, null,
                new DecisionEvaluacionRequest.ContinuarTramite(modo, vincular, true, null), null, null, null);
    }

    @Test
    void sinEquipoUadResponde403() {
        when(usuario.paraLectura()).thenThrow(new UadException(HttpStatus.FORBIDDEN, "SIN_EQUIPO_UAD", "x"));
        final UadException e = assertThrows(UadException.class, () -> service.obtener(UUID.randomUUID()));
        assertEquals("SIN_EQUIPO_UAD", e.getCodigo());
    }

    @Test
    void noticiaDeOtroEquipoResponde404() {
        actua(EQUIPO_4);
        final UadNoticia n = ndi(VinculacionInvestigado.DOCENTE_VINCULADO, TipoReportanteEnum.AFECTADA);
        assertEquals(HttpStatus.NOT_FOUND, assertThrows(UadException.class, () -> service.obtener(n.getId())).getStatus());
    }

    @Test
    void abrirLaEvaluacionNoCreaCasoIdNiCambiaEstado() {
        actua(EQUIPO_3);
        final UadNoticia n = ndi(VinculacionInvestigado.DOCENTE_VINCULADO, TipoReportanteEnum.AFECTADA);
        final UadResponses.NoticiaDetalle d = service.obtener(n.getId());
        assertNull(d.casoId());
        assertEquals(EstadoNoticia.EN_EVALUACION_PRELIMINAR, d.estado());
        verify(noticias, never()).saveAndFlush(any());
        assertTrue(d.accionesDisponibles().contains(AccionNoticia.CONTINUAR_TRAMITE));
    }

    @Test
    void continuarConCasoNuevoGeneraIdEnElServidorSinExpediente() {
        actua(EQUIPO_3);
        final UadNoticia n = ndi(VinculacionInvestigado.DOCENTE_VINCULADO, TipoReportanteEnum.AFECTADA);
        final UadResponses.DecisionEvaluacion r = service.decidir(n.getId(), continuar(2L, ModoCaso.CREAR_NUEVO, null));
        assertEquals(EstadoNoticia.PROCEDE_TRAMITE, r.noticia().estado());
        assertTrue(r.noticia().casoId().matches("CAS-[A-Z0-9]{10}"));
        assertEquals("NDI-2026-000141", r.noticia().consecutivo());
        assertNull(r.noticia().expedienteUad());
        assertEquals(EquipoUad.EQUIPO_3, r.casoUad().equipoResponsable());
        assertEquals(FaseUad.INSTRUCCION, r.casoUad().faseActual());
        assertFalse(r.notificaciones().stream().anyMatch(x -> "ENVIADA".equals(x.estado())));
    }

    @Test
    void versionViejaResponde409() {
        actua(EQUIPO_3);
        final UadNoticia n = ndi(VinculacionInvestigado.DOCENTE_VINCULADO, TipoReportanteEnum.AFECTADA);
        assertEquals("CONFLICTO_VERSION", assertThrows(UadException.class, () -> service.decidir(n.getId(), continuar(1L, ModoCaso.CREAR_NUEVO, null))).getCodigo());
    }

    @Test
    void noticiaConDecisionNoAdmiteOtra() {
        actua(EQUIPO_3);
        final UadNoticia n = ndi(VinculacionInvestigado.DOCENTE_VINCULADO, TipoReportanteEnum.AFECTADA);
        n.setEstado(EstadoNoticia.INHIBITORIA);
        assertEquals("NOTICIA_YA_DECIDIDA", assertThrows(UadException.class, () -> service.decidir(n.getId(), continuar(2L, ModoCaso.CREAR_NUEVO, null))).getCodigo());
    }

    @Test
    void vincularSoloACasoDeLaConsultaYConservaConsecutivo() {
        actua(EQUIPO_3);
        final UadNoticia n = ndi(VinculacionInvestigado.DOCENTE_VINCULADO, TipoReportanteEnum.AFECTADA);
        when(casosAtencion.findByCitaSolicitudAtencionSolicitanteNumeroDocumento("0000000141")).thenReturn(List.of());
        final UadException e = assertThrows(UadException.class, () -> service.decidir(n.getId(), continuar(2L, ModoCaso.VINCULAR_EXISTENTE, "CAS-AJENO")));
        assertNotNull(e.getValidationErrors().get("continuarTramite.casoIdVincular"));
    }

    @Test
    void sinVinculacionDeterminadaNoSePuedeContinuar() {
        actua(EQUIPO_4);
        final UadNoticia n = ndi(VinculacionInvestigado.NO_SE, TipoReportanteEnum.AFECTADA);
        final UadResponses.NoticiaDetalle d = service.obtener(n.getId());
        assertFalse(d.accionesDisponibles().contains(AccionNoticia.CONTINUAR_TRAMITE));
        assertNotNull(d.motivosNoDisponible().get(AccionNoticia.CONTINUAR_TRAMITE));
    }

    @Test
    void clasificarAlOtroEquipoQuitaLaVisibilidad() {
        actua(EQUIPO_3);
        final UadNoticia n = ndi(VinculacionInvestigado.NO_SE, TipoReportanteEnum.AFECTADA);
        final UadResponses.Clasificacion r = service.clasificar(n.getId(), new ClasificacionUadRequest(VinculacionInvestigado.ESTUDIANTE_PREGRADO, 2L));
        assertFalse(r.visibleParaUsuario());
        assertNull(r.noticia());
    }

    @Test
    void enSolicitudIndirectaNoHayPersonaParaConsultarCasos() {
        actua(EQUIPO_3);
        final UadNoticia n = ndi(VinculacionInvestigado.DOCENTE_VINCULADO, TipoReportanteEnum.TERCERO);
        assertEquals("NOTICIA_NO_EVALUABLE", assertThrows(UadException.class, () -> service.casosAsociados(n.getId())).getCodigo());
    }

    @Test
    void ndaNoExponeReportanteNiContacto() {
        actua(EQUIPO_4);
        final UadNoticia n = ndi(VinculacionInvestigado.DOCENTE_CATEDRA, TipoReportanteEnum.AFECTADA);
        n.setTipo(TipoNoticia.NDA);
        n.setReporteCaso(null);
        final UadResponses.NoticiaDetalle d = service.obtener(n.getId());
        assertNull(d.reportante());
        assertNull(d.personaAfectada());
        assertFalse(d.accionesDisponibles().contains(AccionNoticia.SOLICITAR_INFORMACION));
    }

    @Test
    void solicitudDeInformacionNoCreaCasoId() {
        actua(EQUIPO_3);
        final UadNoticia n = ndi(VinculacionInvestigado.DOCENTE_VINCULADO, TipoReportanteEnum.AFECTADA);
        conCuenta(n);
        final DecisionEvaluacionRequest c = new DecisionEvaluacionRequest(TipoDecision.SOLICITAR_INFORMACION, 2L, null, null,
                new DecisionEvaluacionRequest.SolicitudInformacion("ACLARACION_HECHOS", "Precise las fechas de los hechos.", LocalDate.now().plusDays(10)),
                null, null);
        final UadResponses.DecisionEvaluacion r = service.decidir(n.getId(), c);
        assertEquals(EstadoNoticia.PENDIENTE_SUBSANACION, r.noticia().estado());
        assertNull(r.noticia().casoId());
        assertNull(r.casoUad());
    }

    // ------------------------------------------------------------------ entrega 4

    private static final UadUsuarioActual.Actor ADMIN = new UadUsuarioActual.Actor(
            "admin@udea.edu.co", "Admin", List.of(EquipoUad.EQUIPO_3, EquipoUad.EQUIPO_4), false, true);
    private static final UadUsuarioActual.Actor COORD = new UadUsuarioActual.Actor("coord@udea.edu.co", "Coordinación", List.of(), true, false);

    private static void conCuenta(final UadNoticia n) {
        final co.edu.udea.casilda.model.entity.Usuario u = new co.edu.udea.casilda.model.entity.Usuario();
        u.setNombre("Ana María Pérez Gómez");
        u.setEmail("ana@udea.edu.co");
        n.getReporteCaso().setUsuario(u);
    }

    @Test
    void contextoDeAdminYDeCoordinacion() {
        actua(ADMIN);
        final UadResponses.ContextoUsuario admin = service.contexto();
        assertEquals(List.of(EquipoUad.EQUIPO_3, EquipoUad.EQUIPO_4), admin.equipos());
        assertFalse(admin.coordinacion());
        assertEquals(List.of(co.edu.udea.casilda.model.enums.uad.CapacidadUad.VER_NDI, co.edu.udea.casilda.model.enums.uad.CapacidadUad.VER_NDA,
                co.edu.udea.casilda.model.enums.uad.CapacidadUad.EVALUAR_NOTICIA, co.edu.udea.casilda.model.enums.uad.CapacidadUad.VER_CASOS,
                co.edu.udea.casilda.model.enums.uad.CapacidadUad.GESTIONAR_CASO), admin.capacidades());
        actua(COORD);
        final UadResponses.ContextoUsuario coord = service.contexto();
        assertTrue(coord.equipos().isEmpty());
        assertTrue(coord.coordinacion());
        assertEquals(List.of(co.edu.udea.casilda.model.enums.uad.CapacidadUad.VER_NDI, co.edu.udea.casilda.model.enums.uad.CapacidadUad.VER_NDA,
                co.edu.udea.casilda.model.enums.uad.CapacidadUad.VER_CASOS, co.edu.udea.casilda.model.enums.uad.CapacidadUad.LECTURA_GLOBAL),
                coord.capacidades());
    }

    @Test
    void coordinacionLeeCualquierNoticiaPeroSoloConAccionesDeLectura() {
        actua(COORD);
        final UadNoticia n = ndi(VinculacionInvestigado.ESTUDIANTE_PREGRADO, TipoReportanteEnum.AFECTADA);
        final UadResponses.NoticiaDetalle d = service.obtener(n.getId());
        assertTrue(d.accionesDisponibles().stream().allMatch(a -> a == AccionNoticia.DESCARGAR_EVIDENCIAS || a == AccionNoticia.CONSULTAR_CASOS_ASOCIADOS));
        assertTrue(d.accionesDisponibles().contains(AccionNoticia.CONSULTAR_CASOS_ASOCIADOS));
        assertEquals(UadUsuarioActual.SOLO_CONSULTA, d.motivosNoDisponible().get(AccionNoticia.CONTINUAR_TRAMITE));
        assertEquals(UadUsuarioActual.SOLO_CONSULTA, d.motivosNoDisponible().get(AccionNoticia.INHIBITORIO));
    }

    @Test
    void adminDecideComoEquipoInstructorYQuedaLaDecisionEstructurada() {
        actua(ADMIN);
        final UadNoticia n = ndi(VinculacionInvestigado.DOCENTE_VINCULADO, TipoReportanteEnum.AFECTADA);
        final DecisionEvaluacionRequest c = new DecisionEvaluacionRequest(TipoDecision.INHIBITORIO, 2L, "Obs.", null, null,
                new DecisionEvaluacionRequest.Inhibitorio("DUPLICIDAD", "  Ya hay actuación en curso.  "), null);
        final UadResponses.DecisionRegistrada d = service.decidir(n.getId(), c).noticia().decision();
        assertEquals(TipoDecision.INHIBITORIO, d.tipo());
        assertEquals(EquipoUad.EQUIPO_3, d.equipo());
        assertEquals("Admin", d.profesional());
        assertEquals("Obs.", d.observaciones());
        assertEquals("DUPLICIDAD", d.causalCodigo());
        assertEquals("DUPLICIDAD", d.causalNombre());
        assertEquals("Ya hay actuación en curso.", d.justificacion());
        assertNull(d.entidadDestinatariaCodigo());
        assertNull(d.fechaRemision());
        assertNotNull(d.fecha());
    }

    @Test
    void remisionPorCompetenciaEnLaEvaluacionGuardaEntidadYFecha() {
        actua(EQUIPO_3);
        final UadNoticia n = ndi(VinculacionInvestigado.DOCENTE_VINCULADO, TipoReportanteEnum.AFECTADA);
        final LocalDate fecha = LocalDate.now(UadNoticiaService.BOGOTA);
        final DecisionEvaluacionRequest c = new DecisionEvaluacionRequest(TipoDecision.REMISION_COMPETENCIA, 2L, null, null, null, null,
                new DecisionEvaluacionRequest.RemisionCompetencia("EVALUACION_PRELIMINAR", "FISCALIA", fecha, null));
        final UadResponses.DecisionRegistrada d = service.decidir(n.getId(), c).noticia().decision();
        assertEquals(TipoDecision.REMISION_COMPETENCIA, d.tipo());
        assertEquals("FISCALIA", d.entidadDestinatariaCodigo());
        assertEquals("FISCALIA", d.entidadDestinatariaNombre());
        assertEquals(fecha, d.fechaRemision());
        assertNull(d.justificacion());
        assertNull(d.causalCodigo());
        assertEquals(EquipoUad.EQUIPO_3, d.equipo());
    }

    @Test
    void sinDecisionLaNoticiaNoTraeDecision() {
        actua(EQUIPO_3);
        final UadNoticia n = ndi(VinculacionInvestigado.DOCENTE_VINCULADO, TipoReportanteEnum.AFECTADA);
        assertNull(service.obtener(n.getId()).decision());
    }

    @Test
    void sinCuentaNoSePuedeSolicitarInformacion() {
        actua(EQUIPO_3);
        final UadNoticia n = ndi(VinculacionInvestigado.DOCENTE_VINCULADO, TipoReportanteEnum.AFECTADA);
        final UadResponses.NoticiaDetalle d = service.obtener(n.getId());
        assertFalse(d.accionesDisponibles().contains(AccionNoticia.SOLICITAR_INFORMACION));
        assertEquals(UadNoticiaService.SIN_CUENTA, d.motivosNoDisponible().get(AccionNoticia.SOLICITAR_INFORMACION));
        final DecisionEvaluacionRequest c = new DecisionEvaluacionRequest(TipoDecision.SOLICITAR_INFORMACION, 2L, null, null,
                new DecisionEvaluacionRequest.SolicitudInformacion("ACLARACION_HECHOS", "Precise las fechas de los hechos.", LocalDate.now().plusDays(10)),
                null, null);
        final UadException e = assertThrows(UadException.class, () -> service.decidir(n.getId(), c));
        assertEquals(HttpStatus.BAD_REQUEST, e.getStatus());
        assertEquals("VALIDACION", e.getCodigo());

        conCuenta(n);
        assertTrue(service.obtener(n.getId()).accionesDisponibles().contains(AccionNoticia.SOLICITAR_INFORMACION));
    }

    @Test
    void reportanteLlevaNombreCompletoYCamposSeparadosNulos() {
        actua(EQUIPO_3);
        final UadNoticia n = ndi(VinculacionInvestigado.DOCENTE_VINCULADO, TipoReportanteEnum.AFECTADA);
        conCuenta(n);
        final UadResponses.Reportante r = service.obtener(n.getId()).reportante();
        assertEquals("Ana María Pérez Gómez", r.nombreCompleto());
        assertNull(r.primerNombre());
        assertNull(r.segundoNombre());
        assertNull(r.primerApellido());
        assertNull(r.segundoApellido());
    }
}
