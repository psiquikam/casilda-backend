package co.edu.udea.casilda.service.notificacion;

import co.edu.udea.casilda.model.entity.ReporteCaso;
import co.edu.udea.casilda.repository.ReporteCasoRepository;
import co.edu.udea.casilda.service.uad.UadRadicacionService.ReporteCasoRegistradoEvent;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * HU-06: al guardarse un reporte, avisa por correo a quien lo hizo (con el código y la confirmación) y al
 * equipo responsable. Corre después del commit y en segundo plano: el reporte ya quedó guardado y un fallo de
 * correo no lo afecta. El texto lleva solo el código y datos no identificadores.
 */
@Service
@Slf4j
public class NotificacionReporteService {

    private final ReporteCasoRepository reportes;
    private final CorreoNotificacionService correo;
    private final List<String> funcionarios;

    public NotificacionReporteService(
            final ReporteCasoRepository reportes,
            final CorreoNotificacionService correo,
            @Value("${app.notificaciones.reportes.destinatarios:}") final String funcionarios) {
        this.reportes = reportes;
        this.correo = correo;
        this.funcionarios = Arrays.stream(funcionarios.split(","))
                .map(String::trim).filter(s -> !s.isEmpty()).toList();
    }

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    @Transactional(propagation = Propagation.REQUIRES_NEW, readOnly = true)
    public void alRegistrarReporte(final ReporteCasoRegistradoEvent evento) {
        if (!correo.habilitado()) {
            return;
        }
        try {
            reportes.findById(evento.reporteCasoId()).ifPresent(this::notificar);
        } catch (RuntimeException ex) {
            log.error("No se pudieron enviar los correos del reporte {}; el reporte quedó guardado", evento.reporteCasoId(), ex);
        }
    }

    void notificar(final ReporteCaso reporte) {
        final String codigo = reporte.getCodigo();
        final Set<String> avisados = new LinkedHashSet<>();

        final List<String> personas = new ArrayList<>();
        if (reporte.getUsuario() != null) {
            personas.add(reporte.getUsuario().getEmail());
        }
        if (Boolean.TRUE.equals(reporte.getDeseaContacto())) {
            personas.add(reporte.getContactoCorreo());
        }
        for (final String destino : personas) {
            if (destino != null && avisados.add(destino.trim().toLowerCase(Locale.ROOT))) {
                correo.enviar(destino, "CASILDA: recibimos su reporte " + codigo, textoPersona(codigo));
            }
        }
        for (final String destino : funcionarios) {
            if (avisados.add(destino.toLowerCase(Locale.ROOT))) {
                correo.enviar(destino, "CASILDA: nuevo reporte " + codigo, textoFuncionario(reporte));
            }
        }
    }

    static String textoPersona(final String codigo) {
        return """
                CASILDA | Universidad de Antioquia

                Recibimos su reporte. Su código es: %s

                Guárdelo: con él puede consultar el estado de su reporte en CASILDA, en la opción «Consultar caso».
                Por su seguridad, este correo no incluye el contenido de lo que nos contó; solo usted y el equipo
                autorizado pueden verlo dentro de la plataforma.

                Si necesita ayuda inmediata, use la Salida rápida de CASILDA para cerrar la pantalla y comuníquese
                con las líneas de orientación de la Universidad.

                Mensaje automático, por favor no responder.
                """.formatted(codigo);
    }

    static String textoFuncionario(final ReporteCaso reporte) {
        final String ruta = reporte.getRutaActivacion() == null ? "sin dato" : reporte.getRutaActivacion().getNombre();
        return """
                CASILDA | Equipo de atención

                Se registró un nuevo reporte: %s
                Ruta de activación solicitada: %s
                Fecha de registro: %s

                Los datos personales y el relato están disponibles únicamente en la plataforma.

                Mensaje automático, por favor no responder.
                """.formatted(reporte.getCodigo(), ruta, reporte.getFechaRegistro());
    }
}
