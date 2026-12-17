package co.edu.udea.casilda.dto.request;

import lombok.Data;

/** Grupo de atención asignado a mano (1 a 6); nulo devuelve el caso al cálculo automático. */
@Data
public class GrupoAtencionRequest {
    private Integer grupo;
}
