package co.edu.udea.casilda.service.notificacion;

import co.edu.udea.casilda.model.entity.Cita;
import co.edu.udea.casilda.model.entity.CorreoPersona;
import co.edu.udea.casilda.model.entity.EstadoCita;
import co.edu.udea.casilda.model.entity.Persona;
import co.edu.udea.casilda.model.entity.ReporteCaso;
import co.edu.udea.casilda.model.entity.RutaActivacion;
import co.edu.udea.casilda.model.entity.SolicitudAtencion;
import co.edu.udea.casilda.model.entity.Usuario;
import co.edu.udea.casilda.repository.CitaRepository;
import co.edu.udea.casilda.repository.CorreoPersonaRepository;
import co.edu.udea.casilda.repository.ReporteCasoRepository;
import co.edu.udea.casilda.service.uad.UadRadicacionService.ReporteCasoRegistradoEvent;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.mail.MailSendException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/** HU-06 (correo al crear un reporte) y HU-07 (recordatorio de cita 24 h antes), sin base de datos ni SMTP. */
class NotificacionesFase2Test {

    private final JavaMailSender smtp = mock(JavaMailSender.class);
    private final CorreoNotificacionService correo = new CorreoNotificacionService(smtp, true, "casilda@example.com");

    // ---------- Correo ----------

    @Test
    void sinHabilitarONiRemitenteNoSaleNada() {
        assertFalse(new CorreoNotificacionService(smtp, false, "casilda@example.com").enviar("a@example.com", "x", "y"));
        assertFalse(new CorreoNotificacionService(smtp, true, "").enviar("a@example.com", "x", "y"));
        verifyNoInteractions(smtp);
    }

    @Test
    void unDestinatarioInvalidoOUnFalloDeSmtpNoLanzan() {
        assertFalse(correo.enviar("no-es-correo", "x", "y"));
        assertFalse(correo.enviar(null, "x", "y"));
        doThrow(new MailSendException("caído")).when(smtp).send(any(SimpleMailMessage.class));
        assertFalse(correo.enviar("a@example.com", "x", "y"));
    }

    // ---------- HU-06 ----------

    private ReporteCaso reporte(final String correoUsuario) {
        final ReporteCaso r = new ReporteCaso();
        r.setCodigo("CAS-ABC123");
        r.setFechaRegistro(Instant.parse("2026-12-14T15:00:00Z"));
        r.setDescripcionHechos("RELATO PRIVADO que no debe salir por correo");
        final RutaActivacion ruta = new RutaActivacion();
        ruta.setNombre("Ruta Violeta");
        r.setRutaActivacion(ruta);
        if (correoUsuario != null) {
            final Usuario u = new Usuario();
            u.setEmail(correoUsuario);
            r.setUsuario(u);
        }
        return r;
    }

    private NotificacionReporteService servicioReportes(final ReporteCasoRepository repo, final String funcionarios) {
        return new NotificacionReporteService(repo, correo, funcionarios);
    }

    @Test
    void alCrearUnReporteAvisaALaPersonaYALosFuncionariosSinElRelato() {
        final ReporteCasoRepository repo = mock(ReporteCasoRepository.class);
        when(repo.findById(7L)).thenReturn(Optional.of(reporte("persona@example.com")));

        servicioReportes(repo, "uno@example.com, dos@example.com").alRegistrarReporte(new ReporteCasoRegistradoEvent(7L));

        final ArgumentCaptor<SimpleMailMessage> enviados = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(smtp, times(3)).send(enviados.capture());
        final List<SimpleMailMessage> mensajes = enviados.getAllValues();
        assertEquals("persona@example.com", mensajes.get(0).getTo()[0]);
        assertTrue(mensajes.get(0).getText().contains("CAS-ABC123"));
        assertTrue(mensajes.get(1).getText().contains("Ruta Violeta"));
        mensajes.forEach(m -> assertFalse(m.getText().contains("RELATO PRIVADO"), "el correo no debe llevar el relato"));
    }

    @Test
    void noAvisaDosVecesALaMismaDireccion() {
        final ReporteCasoRepository repo = mock(ReporteCasoRepository.class);
        final ReporteCaso r = reporte("misma@example.com");
        r.setDeseaContacto(true);
        r.setContactoCorreo("MISMA@example.com");
        when(repo.findById(1L)).thenReturn(Optional.of(r));

        servicioReportes(repo, "misma@example.com").alRegistrarReporte(new ReporteCasoRegistradoEvent(1L));

        verify(smtp, times(1)).send(any(SimpleMailMessage.class));
    }

    @Test
    void unReporteAnonimoSoloAvisaALosFuncionarios() {
        final ReporteCasoRepository repo = mock(ReporteCasoRepository.class);
        when(repo.findById(2L)).thenReturn(Optional.of(reporte(null)));

        servicioReportes(repo, "equipo@example.com").alRegistrarReporte(new ReporteCasoRegistradoEvent(2L));

        final ArgumentCaptor<SimpleMailMessage> enviados = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(smtp).send(enviados.capture());
        assertEquals("equipo@example.com", enviados.getValue().getTo()[0]);
    }

    @Test
    void conLasNotificacionesApagadasNiSiquieraConsultaElReporte() {
        final ReporteCasoRepository repo = mock(ReporteCasoRepository.class);
        new NotificacionReporteService(repo, new CorreoNotificacionService(smtp, false, ""), "x@example.com")
                .alRegistrarReporte(new ReporteCasoRegistradoEvent(3L));
        verifyNoInteractions(repo, smtp);
    }

    // ---------- HU-07 ----------

    private static final ZoneId BOGOTA = ZoneId.of("America/Bogota");
    private final Clock reloj = Clock.fixed(Instant.parse("2026-12-14T15:00:00Z"), BOGOTA); // 10:00 en Bogotá

    private Cita cita(final LocalDateTime fecha) {
        final Persona persona = new Persona();
        persona.setId(9L);
        final SolicitudAtencion solicitud = new SolicitudAtencion();
        solicitud.setSolicitante(persona);
        final Cita c = new Cita();
        c.setId(5L);
        c.setSolicitudAtencion(solicitud);
        c.setFecha(fecha);
        c.setEstadoCita(new EstadoCita());
        return c;
    }

    @Test
    void enviaElRecordatorioUnaSolaVezYLoMarca() {
        final CitaRepository citas = mock(CitaRepository.class);
        final CorreoPersonaRepository correos = mock(CorreoPersonaRepository.class);
        final Cita c = cita(LocalDateTime.of(2026, 12, 15, 9, 30));
        final LocalDateTime ahora = LocalDateTime.now(reloj);
        when(citas.findParaRecordatorio(any(), eq(ahora), eq(ahora.plusHours(24)))).thenReturn(List.of(c));
        final CorreoPersona cp = new CorreoPersona();
        cp.setCorreo("persona@example.com");
        when(correos.findByIdpersona(9L)).thenReturn(List.of(cp));

        final RecordatorioCitaService servicio = new RecordatorioCitaService(citas, correos, correo, true, reloj);

        assertEquals(1, servicio.procesar());
        assertEquals(ahora, c.getRecordatorioEnviadoEn());
        final ArgumentCaptor<SimpleMailMessage> enviados = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(smtp).send(enviados.capture());
        assertEquals("persona@example.com", enviados.getValue().getTo()[0]);
        assertTrue(enviados.getValue().getText().contains("2026"));
        assertTrue(enviados.getValue().getText().contains("9:30"));
    }

    @Test
    void siNoHayCorreoOFallaElEnvioLaCitaQuedaPendiente() {
        final CitaRepository citas = mock(CitaRepository.class);
        final CorreoPersonaRepository correos = mock(CorreoPersonaRepository.class);
        final Cita sinCorreo = cita(LocalDateTime.of(2026, 12, 15, 8, 0));
        when(citas.findParaRecordatorio(any(), any(), any())).thenReturn(List.of(sinCorreo));
        when(correos.findByIdpersona(9L)).thenReturn(List.of());

        final RecordatorioCitaService servicio = new RecordatorioCitaService(citas, correos, correo, true, reloj);

        assertEquals(0, servicio.procesar());
        assertNull(sinCorreo.getRecordatorioEnviadoEn());
        verifyNoInteractions(smtp);
    }

    @Test
    void laTareaProgramadaNoHaceNadaSiEstaApagada() {
        final CitaRepository citas = mock(CitaRepository.class);
        new RecordatorioCitaService(citas, mock(CorreoPersonaRepository.class), correo, false, reloj).enviarPendientes();
        verifyNoInteractions(citas, smtp);
    }
}
