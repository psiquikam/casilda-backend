package co.edu.udea.casilda.exception;

/**
 * La operación no aplica al estado actual del recurso (HTTP 409).
 */
public class ConflictoEstadoException extends RuntimeException {

    public ConflictoEstadoException(final String message) {
        super(message);
    }
}
