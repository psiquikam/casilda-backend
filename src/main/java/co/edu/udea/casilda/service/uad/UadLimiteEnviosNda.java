package co.edu.udea.casilda.service.uad;

import co.edu.udea.casilda.exception.UadLimiteEnviosException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.util.ArrayDeque;
import java.util.Base64;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Límite de envíos de la queja anónima (T1, T2). Por origen: {@code corta.maximo} envíos por {@code corta.ventana}
 * y {@code larga.maximo} por {@code larga.ventana} (por defecto 3 por 10 minutos y 10 por 24 horas).
 *
 * <p>Anonimato (D-UAD-02): la IP nunca se guarda. La clave es un HMAC-SHA256 de la IP con una sal aleatoria que se
 * genera al arrancar y no se persiste; al reiniciar, las claves anteriores dejan de poder relacionarse con nada.
 * Todo vive en memoria, con un máximo de claves: si se llena, se descartan primero las de uso más antiguo y las
 * entradas expiran con la ventana larga. Con varias instancias, cada una cuenta por separado.</p>
 *
 * <p>Propiedades (todas opcionales): {@code uad.nda.limite.habilitado}, {@code uad.nda.limite.corta.maximo},
 * {@code uad.nda.limite.corta.ventana}, {@code uad.nda.limite.larga.maximo}, {@code uad.nda.limite.larga.ventana},
 * {@code uad.nda.limite.max-claves}.</p>
 */
@Component
public class UadLimiteEnviosNda {

    private final boolean habilitado;
    private final int maximoCorto;
    private final Duration ventanaCorta;
    private final int maximoLargo;
    private final Duration ventanaLarga;
    private final int maxClaves;
    private final Clock reloj;
    private final byte[] sal = new byte[32];

    /** Marcas de tiempo (ms) de los envíos aceptados por clave, en orden de acceso (LRU). */
    private final LinkedHashMap<String, Deque<Long>> envios;

    @Autowired
    public UadLimiteEnviosNda(
            @Value("${uad.nda.limite.habilitado:true}") final boolean habilitado,
            @Value("${uad.nda.limite.corta.maximo:3}") final int maximoCorto,
            @Value("${uad.nda.limite.corta.ventana:PT10M}") final Duration ventanaCorta,
            @Value("${uad.nda.limite.larga.maximo:10}") final int maximoLargo,
            @Value("${uad.nda.limite.larga.ventana:PT24H}") final Duration ventanaLarga,
            @Value("${uad.nda.limite.max-claves:10000}") final int maxClaves) {
        this(habilitado, maximoCorto, ventanaCorta, maximoLargo, ventanaLarga, maxClaves, Clock.systemUTC());
    }

    UadLimiteEnviosNda(
            final boolean habilitado, final int maximoCorto, final Duration ventanaCorta, final int maximoLargo, final Duration ventanaLarga,
            final int maxClaves, final Clock reloj) {
        this.habilitado = habilitado;
        this.maximoCorto = maximoCorto;
        this.ventanaCorta = ventanaCorta;
        this.maximoLargo = maximoLargo;
        this.ventanaLarga = ventanaLarga;
        this.maxClaves = Math.max(1, maxClaves);
        this.reloj = reloj;
        new SecureRandom().nextBytes(sal);
        this.envios = new LinkedHashMap<>(16, 0.75f, true) {
            @Override
            protected boolean removeEldestEntry(final Map.Entry<String, Deque<Long>> mayor) {
                return size() > UadLimiteEnviosNda.this.maxClaves;
            }
        };
    }

    /**
     * Registra un envío del origen o lanza 429 {@code DEMASIADOS_ENVIOS} con los segundos que faltan para que se libere
     * un cupo. {@code ip} puede ser nula (todos los orígenes desconocidos comparten clave).
     */
    public void registrar(final String ip) {
        if (!habilitado) return;
        final String clave = clave(ip == null ? "" : ip);
        final long ahora = reloj.millis();
        synchronized (envios) {
            final Deque<Long> marcas = envios.computeIfAbsent(clave, k -> new ArrayDeque<>());
            while (!marcas.isEmpty() && marcas.peekFirst() <= ahora - ventanaLarga.toMillis()) marcas.pollFirst();
            final long enVentanaCorta = marcas.stream().filter(t -> t > ahora - ventanaCorta.toMillis()).count();
            long esperaMs = 0;
            if (enVentanaCorta >= maximoCorto) {
                final long masAntiguaCorta = marcas.stream().filter(t -> t > ahora - ventanaCorta.toMillis()).findFirst().orElse(ahora);
                esperaMs = Math.max(esperaMs, masAntiguaCorta + ventanaCorta.toMillis() - ahora);
            }
            if (marcas.size() >= maximoLargo) {
                esperaMs = Math.max(esperaMs, marcas.peekFirst() + ventanaLarga.toMillis() - ahora);
            }
            if (esperaMs > 0) {
                throw new UadLimiteEnviosException((esperaMs + 999) / 1000);
            }
            marcas.addLast(ahora);
        }
    }

    int clavesEnMemoria() {
        synchronized (envios) {
            return envios.size();
        }
    }

    /** HMAC-SHA256 de la IP con la sal efímera. Nunca se guarda ni registra la IP en claro. */
    String clave(final String ip) {
        try {
            final Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(sal, "HmacSHA256"));
            return Base64.getEncoder().encodeToString(mac.doFinal(ip.getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException("HmacSHA256 no disponible", ex);
        }
    }
}
