package co.edu.udea.casilda.service.uad;

import co.edu.udea.casilda.exception.UadLimiteEnviosException;
import org.junit.jupiter.api.Test;
import org.springframework.boot.convert.ApplicationConversionService;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Límite de envíos de la NDA (T1/T2): ventanas, Retry-After, memoria acotada y clave sin IP en claro. */
class UadLimiteEnviosNdaTest {

    private final AtomicLong ahora = new AtomicLong(Instant.parse("2026-12-15T12:00:00Z").toEpochMilli());
    private final Clock reloj = new Clock() {
        @Override
        public ZoneOffset getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(final ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return Instant.ofEpochMilli(ahora.get());
        }
    };

    private UadLimiteEnviosNda limite(final int maxClaves) {
        return new UadLimiteEnviosNda(true, 3, Duration.ofMinutes(10), 10, Duration.ofHours(24), maxClaves, reloj);
    }

    @Test
    void cuartoEnvioEnDiezMinutosDa429ConRetryAfter() {
        final UadLimiteEnviosNda l = limite(100);
        for (int i = 0; i < 3; i++) {
            l.registrar("203.0.113.7");
            ahora.addAndGet(60_000);
        }
        final UadLimiteEnviosException e = assertThrows(UadLimiteEnviosException.class, () -> l.registrar("203.0.113.7"));
        assertEquals("DEMASIADOS_ENVIOS", e.getCodigo());
        assertEquals(429, e.getStatus().value());
        // El primero fue hace 3 minutos: faltan 7 minutos.
        assertEquals(420, e.getRetryAfterSegundos());
        // Otro origen no se ve afectado.
        assertDoesNotThrow(() -> l.registrar("203.0.113.8"));
        // Pasada la ventana corta, vuelve a aceptar.
        ahora.addAndGet(Duration.ofMinutes(8).toMillis());
        assertDoesNotThrow(() -> l.registrar("203.0.113.7"));
    }

    @Test
    void onceEnvioEn24HorasDa429() {
        final UadLimiteEnviosNda l = limite(100);
        for (int i = 0; i < 10; i++) {
            l.registrar("198.51.100.1");
            ahora.addAndGet(Duration.ofMinutes(11).toMillis());
        }
        final UadLimiteEnviosException e = assertThrows(UadLimiteEnviosException.class, () -> l.registrar("198.51.100.1"));
        assertTrue(e.getRetryAfterSegundos() > 0);
        ahora.addAndGet(Duration.ofHours(23).toMillis());
        assertDoesNotThrow(() -> l.registrar("198.51.100.1"));
    }

    @Test
    void unRechazoNoConsumeCupo() {
        final UadLimiteEnviosNda l = limite(100);
        for (int i = 0; i < 3; i++) l.registrar("192.0.2.1");
        for (int i = 0; i < 5; i++) assertThrows(UadLimiteEnviosException.class, () -> l.registrar("192.0.2.1"));
        ahora.addAndGet(Duration.ofMinutes(10).toMillis() + 1);
        assertDoesNotThrow(() -> l.registrar("192.0.2.1"));
    }

    @Test
    void memoriaAcotadaYClaveSinIpEnClaro() {
        final UadLimiteEnviosNda l = limite(5);
        for (int i = 0; i < 50; i++) l.registrar("10.0.0." + i);
        assertEquals(5, l.clavesEnMemoria());
        final String clave = l.clave("10.0.0.1");
        assertFalse(clave.contains("10.0.0.1"));
        assertEquals(clave, l.clave("10.0.0.1"));
        // La sal es por instancia: otra instancia (otro arranque) produce otra clave.
        assertNotEquals(clave, limite(5).clave("10.0.0.1"));
    }

    @Test
    void deshabilitadoNoLimita() {
        final UadLimiteEnviosNda l = new UadLimiteEnviosNda(false, 1, Duration.ofMinutes(10), 1, Duration.ofHours(24), 10, reloj);
        for (int i = 0; i < 5; i++) assertDoesNotThrow(() -> l.registrar("192.0.2.9"));
    }

    @Test
    void origenDesconocidoComparteClave() {
        final UadLimiteEnviosNda l = limite(100);
        for (int i = 0; i < 3; i++) l.registrar(null);
        assertThrows(UadLimiteEnviosException.class, () -> l.registrar(null));
    }

    @Test
    void springCreaElBeanConLosValoresPorDefecto() {
        // Regresión: con dos constructores y ninguno marcado, Spring no podía crear el bean y no arrancaba el contexto.
        // Como en la aplicación: Spring Boot registra su servicio de conversión (String -> Duration, p. ej. PT10M).
        new ApplicationContextRunner()
                .withInitializer(c -> c.getBeanFactory().setConversionService(ApplicationConversionService.getSharedInstance()))
                .withBean(UadLimiteEnviosNda.class)
                .run(contexto -> {
                    assertTrue(contexto.getStartupFailure() == null, () -> String.valueOf(contexto.getStartupFailure()));
                    final UadLimiteEnviosNda l = contexto.getBean(UadLimiteEnviosNda.class);
                    for (int i = 0; i < 3; i++) l.registrar("203.0.113.7");
                    assertThrows(UadLimiteEnviosException.class, () -> l.registrar("203.0.113.7"));
                });
    }
}
