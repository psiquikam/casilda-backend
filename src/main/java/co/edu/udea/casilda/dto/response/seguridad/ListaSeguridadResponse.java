package co.edu.udea.casilda.dto.response.seguridad;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Página de resultados con la forma {@code { items, total }} que espera el front.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ListaSeguridadResponse<T> {
    private List<T> items;
    private long total;
    private int page;
    private int size;
}
