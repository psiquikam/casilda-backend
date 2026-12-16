package co.edu.udea.casilda.exception;

import lombok.Getter;
import org.springframework.http.HttpStatus;

/** 429 {@code DEMASIADOS_ENVIOS} de la queja anónima, con los segundos para {@code Retry-After} (T1). */
@Getter
public class UadLimiteEnviosException extends UadException {

    private final long retryAfterSegundos;

    public UadLimiteEnviosException(final long retryAfterSegundos) {
        super(HttpStatus.TOO_MANY_REQUESTS, "DEMASIADOS_ENVIOS", "Ha enviado varias quejas en poco tiempo. Intente de nuevo más tarde.");
        this.retryAfterSegundos = Math.max(1, retryAfterSegundos);
    }
}
