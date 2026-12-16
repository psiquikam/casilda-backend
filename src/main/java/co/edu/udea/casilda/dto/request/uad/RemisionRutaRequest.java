package co.edu.udea.casilda.dto.request.uad;

import co.edu.udea.casilda.model.enums.uad.ActorRuta;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * {@code POST /uad/casos/{id}/remisiones-ruta} (P5). El servidor vuelve a medir {@code motivo} sin espacios al
 * inicio y al final.
 */
public record RemisionRutaRequest(
        @NotNull(message = "Seleccione el actor de la Ruta al que remite.") ActorRuta actorDestino,
        @NotBlank(message = "Describa el motivo de la remisión.")
        @Size(min = 10, max = 2000, message = "El motivo debe tener entre 10 y 2000 caracteres.") String motivo,
        @NotNull(message = "Falta la versión del caso.") Long version
) {
}
