package co.edu.udea.casilda.exception;

/**
 * El usuario está autenticado pero su rol no le permite la operación (HTTP 403).
 */
public class AccesoDenegadoException extends RuntimeException {

    public AccesoDenegadoException(final String message) {
        super(message);
    }
}
