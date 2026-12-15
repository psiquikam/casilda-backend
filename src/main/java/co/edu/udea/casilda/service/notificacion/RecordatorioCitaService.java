package co.edu.udea.casilda.service.notificacion;

import co.edu.udea.casilda.model.entity.Cita;
import co.edu.udea.casilda.model.entity.CorreoPersona;
import co.edu.udea.casilda.model.enums.EstadoCitaEnum;
import co.edu.udea.casilda.repository.CitaRepository;
import co.edu.udea.casilda.repository.CorreoPersonaRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

/**
 * HU-07: envía a la persona un correo recordatorio cuando faltan 24 horas o menos para su cita. Cada cita se
 * avisa una sola vez ({@code recordatorioEnviadoEn}); si se reprograma, la marca se reinicia. La tarea solo
 * actúa con {@code app.notificaciones.citas.habilitado=true} y el correo configurado.
 */
@Service
@Slf4j
public class RecordatorioCitaService {

    static final int HORAS_ANTICIPACION = 24;
    private static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("EEEE d 'de' MMMM 'de' yyyy", Locale.forLanguageTag("es-CO"));
    private static final DateTimeFormatter HORA = DateTimeFormatter.ofPattern("h:mm a", Locale.forLanguageTag("es-CO"));

    private final CitaRepository citas;
    private final CorreoPersonaRepository correos;
    private final CorreoNotificacionService correo;
    private final boolean habilitado;
    private final Clock reloj;

    @Autowired
    public RecordatorioCitaService(
            final CitaRepository citas,
            final CorreoPersonaRepository correos,
            final CorreoNotificacionService correo,
            @Value("${app.notificaciones.citas.habilitado:false}") final boolean habilitado,
            @Value("${app.equipo-atencion.zona-horaria:America/Bogota}") final String zona) {
        this(citas, correos, correo, habilitado, Clock.system(ZoneId.of(zona)));
    }

    RecordatorioCitaService(
            final CitaRepository citas, final CorreoPersonaRepository correos,
            final CorreoNotificacionService correo, final boolean habilitado, final Clock reloj) {
        this.citas = citas;
        this.correos = correos;
        this.correo = correo;
        this.habilitado = habilitado;
        this.reloj = reloj;
    }

    @Scheduled(fixedDelayString = "${app.notificaciones.citas.intervalo-ms:600000}", initialDelay = 60000)
    public void enviarPendientes() {
        if (habilitado && correo.habilitado()) {
            final int enviados = procesar();
            if (enviados > 0) {
                log.info("Recordatorios de cita enviados: {}", enviados);
            }
        }
    }

    /** @return cuántos recordatorios salieron. */
    @Transactional
    public int procesar() {
        final LocalDateTime ahora = LocalDateTime.now(reloj);
        final List<Cita> pendientes = citas.findParaRecordatorio(
                List.of(EstadoCitaEnum.PROGRAMADA.getId(), EstadoCitaEnum.REPROGRAMADA.getId()),
                ahora, ahora.plusHours(HORAS_ANTICIPACION));
        int enviados = 0;
        for (final Cita cita : pendientes) {
            try {
                if (avisar(cita)) {
                    cita.setRecordatorioEnviadoEn(ahora);
                    enviados++;
                }
            } catch (RuntimeException ex) {
                log.error("No se pudo enviar el recordatorio de la cita {}", cita.getId(), ex);
            }
        }
        return enviados;
    }

    private boolean avisar(final Cita cita) {
        final Long idPersona = cita.getSolicitudAtencion().getSolicitante().getId();
        final String destino = correos.findByIdpersona(idPersona).stream()
                .map(CorreoPersona::getCorreo)
                .filter(c -> c != null && !c.isBlank())
                .findFirst().orElse(null);
        if (destino == null) {
            return false;
        }
        return correo.enviar(destino, "CASILDA: recordatorio de su cita", texto(cita.getFecha()));
    }

    static String texto(final LocalDateTime fecha) {
        return """
                CASILDA | Equipo de atención

                Le recordamos que tiene una cita de atención programada:

                Fecha: %s
                Hora: %s

                Si no puede asistir o necesita cambiarla, comuníquese con el equipo de atención por los canales
                que le indicaron al agendarla. Los detalles de su proceso se consultan solo dentro de CASILDA.

                Mensaje automático, por favor no responder.
                """.formatted(FECHA.format(fecha), HORA.format(fecha));
    }
}
