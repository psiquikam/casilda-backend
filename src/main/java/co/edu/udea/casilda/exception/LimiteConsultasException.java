package co.edu.udea.casilda.exception;

/**
 * El usuario superó el número de consultas permitido en la ventana de tiempo (HTTP 429).
 */
public class LimiteConsultasException extends RuntimeException {

    public LimiteConsultasException(final String message) {
        super(message);
    }
}
