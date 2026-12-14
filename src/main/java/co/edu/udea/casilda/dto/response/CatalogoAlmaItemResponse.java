package co.edu.udea.casilda.dto.response;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class CatalogoAlmaItemResponse {
    private String codigo;
    private String etiqueta;
    private Boolean activo;
    /** Solo viajan cuando el ítem los tiene: los catálogos anteriores responden igual que antes. */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    private String grupo;
    @JsonInclude(JsonInclude.Include.NON_NULL)
    private String padre;
}
