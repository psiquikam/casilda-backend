package co.edu.udea.casilda.service.seguridad;

import co.edu.udea.casilda.exception.FieldValidationException;
import co.edu.udea.casilda.model.enums.seguridad.CatalogoSeguridad;
import org.springframework.util.StringUtils;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Acumula errores de validación por campo y los lanza juntos como {@link FieldValidationException}
 * ({@code 400} con {@code validationErrors}). Convierte códigos de catálogo y fechas sin propagar errores de
 * Jackson.
 */
final class ErroresCampo {

    private final Map<String, String> errores = new LinkedHashMap<>();

    void agregar(final String campo, final String mensaje) {
        errores.putIfAbsent(campo, mensaje);
    }

    boolean tiene(final String campo) {
        return errores.containsKey(campo);
    }

    void lanzarSiHay() {
        if (!errores.isEmpty()) {
            throw new FieldValidationException(Map.copyOf(errores));
        }
    }

    <E extends Enum<E> & CatalogoSeguridad> E codigo(final Class<E> tipo, final String valor, final String campo,
                                                     final boolean obligatorio) {
        if (!StringUtils.hasText(valor)) {
            if (obligatorio) {
                agregar(campo, "Seleccione una opción.");
            }
            return null;
        }
        try {
            return Enum.valueOf(tipo, valor.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            agregar(campo, "Seleccione una opción válida.");
            return null;
        }
    }

    Instant fecha(final String valor, final String campo) {
        if (!StringUtils.hasText(valor)) {
            return null;
        }
        try {
            return OffsetDateTime.parse(valor.trim()).toInstant();
        } catch (DateTimeParseException ex) {
            agregar(campo, "Use una fecha y hora válidas con zona horaria (ISO 8601).");
            return null;
        }
    }

    static String texto(final String valor) {
        return StringUtils.hasText(valor) ? valor.trim() : null;
    }
}
