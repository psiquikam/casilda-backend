package co.edu.udea.casilda.exception;

import com.fasterxml.jackson.annotation.JsonInclude;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Errores del módulo UAD. Devuelve los mismos campos que {@code ErrorResponse}/{@code ValidationErrorResponse}
 * más {@code codigo} (extensión propuesta en {@code openapi-uad.yaml}), sin cambiar el formato global.
 * Va antes que {@link GlobalExceptionHandler} y solo aplica a los controladores de {@code controller.uad}.
 *
 * <p>Entrega 4 (T4): todo 400 de UAD lleva {@code codigo: VALIDACION}, también los de {@code @Valid}, los de tipo
 * de parámetro inválido (antes 500), los de parámetro obligatorio ausente y los de JSON ilegible. El 429 de la NDA
 * lleva {@code Retry-After}.</p>
 */
@RestControllerAdvice(basePackages = "co.edu.udea.casilda.controller.uad")
@Order(Ordered.HIGHEST_PRECEDENCE)
public class UadExceptionHandler {

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record UadErrorResponse(
            LocalDateTime timestamp,
            int status,
            String error,
            String message,
            String path,
            String codigo,
            Map<String, String> validationErrors
    ) {
    }

    @ExceptionHandler(UadException.class)
    public ResponseEntity<UadErrorResponse> handleUad(final UadException ex, final WebRequest request) {
        return respuesta(ex.getStatus(), ex.getCodigo(), ex.getMessage(), ex.getValidationErrors(), request);
    }

    @ExceptionHandler(UadLimiteEnviosException.class)
    public ResponseEntity<UadErrorResponse> handleLimite(final UadLimiteEnviosException ex, final WebRequest request) {
        final ResponseEntity<UadErrorResponse> base = respuesta(ex.getStatus(), ex.getCodigo(), ex.getMessage(), null, request);
        return ResponseEntity.status(base.getStatusCode())
                .header("Retry-After", String.valueOf(ex.getRetryAfterSegundos()))
                .body(base.getBody());
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<UadErrorResponse> handleValid(final MethodArgumentNotValidException ex, final WebRequest request) {
        final Map<String, String> errores = new LinkedHashMap<>();
        ex.getBindingResult().getAllErrors().forEach(error -> errores.putIfAbsent(
                error instanceof FieldError f ? f.getField() : error.getObjectName(), error.getDefaultMessage()));
        return validacion(errores, request);
    }

    /** Enum, UUID o fecha inválidos en un parámetro: error del cliente (antes caía en el 500 genérico). */
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<UadErrorResponse> handleTipo(final MethodArgumentTypeMismatchException ex, final WebRequest request) {
        return validacion(Map.of(ex.getName(), "Valor no válido."), request);
    }

    @ExceptionHandler(MissingServletRequestParameterException.class)
    public ResponseEntity<UadErrorResponse> handleFalta(final MissingServletRequestParameterException ex, final WebRequest request) {
        return validacion(Map.of(ex.getParameterName(), "Dato obligatorio."), request);
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<UadErrorResponse> handleIlegible(final HttpMessageNotReadableException ex, final WebRequest request) {
        return validacion(null, request);
    }

    private ResponseEntity<UadErrorResponse> validacion(final Map<String, String> errores, final WebRequest request) {
        return respuesta(HttpStatus.BAD_REQUEST, "VALIDACION", "Revise los datos marcados.", errores, request);
    }

    /** Dos transacciones sobre la misma noticia o caso: la segunda pierde con 409 (bloqueo optimista). */
    @ExceptionHandler(ObjectOptimisticLockingFailureException.class)
    public ResponseEntity<UadErrorResponse> handleVersion(final ObjectOptimisticLockingFailureException ex, final WebRequest request) {
        return respuesta(HttpStatus.CONFLICT, "CONFLICTO_VERSION", "La información cambió mientras trabajaba.", null, request);
    }

    private ResponseEntity<UadErrorResponse> respuesta(
            final HttpStatus status, final String codigo, final String mensaje, final Map<String, String> errores, final WebRequest request) {
        final UadErrorResponse cuerpo = new UadErrorResponse(
                LocalDateTime.now(),
                status.value(),
                status.getReasonPhrase(),
                mensaje,
                request.getDescription(false).replace("uri=", ""),
                codigo,
                errores);
        return ResponseEntity.status(status).body(cuerpo);
    }
}
