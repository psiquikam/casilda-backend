package co.edu.udea.casilda.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Habilita las tareas en segundo plano: los correos (para que un SMTP lento no retrase la respuesta al usuario)
 * y el recordatorio de citas. Cada tarea se activa con su propia propiedad {@code app.notificaciones.*}.
 */
@Configuration
@EnableAsync
@EnableScheduling
public class TareasConfig {
}
