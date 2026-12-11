package co.edu.udea.casilda.dto.request.seguridad;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

/**
 * Cuerpo de {@code POST /seguridad/registros/{id}/crear-caso}: clasificación del analista. Las categorías son
 * códigos de MODALIDADES_VIOLENCIA del front y se exigen si es VBG.
 */
@Data
public class CrearCasoRegistroRequest {

    @NotNull(message = "Indique si es violencia basada en género.")
    private Boolean esVbg;

    @Size(max = 30, message = "Seleccione máximo 30 categorías.")
    private List<@Pattern(regexp = "^[a-z0-9-]{1,60}$", message = "Categoría inválida.") String> categorias;
}
