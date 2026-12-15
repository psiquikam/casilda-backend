package co.edu.udea.casilda.service.notificacion;

import jakarta.mail.internet.AddressException;
import jakarta.mail.internet.InternetAddress;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;

/**
 * Envío de correos de notificación a personas usuarias y funcionarias. Nunca lanza: un correo que falla se
 * registra en el log y no deshace lo que lo originó. Los textos no deben llevar datos personales ni el relato
 * de los hechos: el detalle se consulta solo dentro de CASILDA.
 */
@Service
@Slf4j
public class CorreoNotificacionService {

    private final JavaMailSender mailSender;
    private final boolean habilitado;
    private final String remitente;

    public CorreoNotificacionService(
            final JavaMailSender mailSender,
            @Value("${app.notificaciones.habilitado:false}") final boolean habilitado,
            @Value("${app.notificaciones.remitente:}") final String remitente) {
        this.mailSender = mailSender;
        this.habilitado = habilitado;
        this.remitente = remitente == null ? "" : remitente.trim();
    }

    public boolean habilitado() {
        return habilitado && !remitente.isBlank();
    }

    /** @return {@code true} si el correo salió hacia el servidor SMTP. */
    public boolean enviar(final String destinatario, final String asunto, final String texto) {
        if (!habilitado()) {
            log.debug("Notificaciones por correo desactivadas; no se envía «{}»", asunto);
            return false;
        }
        if (!direccionValida(destinatario)) {
            log.warn("Correo de notificación omitido: destinatario inválido");
            return false;
        }
        try {
            final SimpleMailMessage mensaje = new SimpleMailMessage();
            mensaje.setFrom(remitente);
            mensaje.setTo(destinatario.trim());
            mensaje.setSubject(asunto);
            mensaje.setText(texto);
            mailSender.send(mensaje);
            return true;
        } catch (RuntimeException ex) {
            log.error("No se pudo enviar el correo «{}»", asunto, ex);
            return false;
        }
    }

    static boolean direccionValida(final String direccion) {
        if (direccion == null || direccion.isBlank()) {
            return false;
        }
        try {
            new InternetAddress(direccion.trim(), true).validate();
            return true;
        } catch (AddressException ex) {
            return false;
        }
    }
}
