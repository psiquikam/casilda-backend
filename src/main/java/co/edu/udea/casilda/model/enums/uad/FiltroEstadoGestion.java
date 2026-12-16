package co.edu.udea.casilda.model.enums.uad;

import java.util.EnumSet;
import java.util.Set;

/**
 * Filtro {@code estadoGestion} de {@code GET /uad/casos}. Solo tiene efecto con lectura global (ADMIN y
 * coordinación); los equipos ven siempre su bandeja activa.
 */
public enum FiltroEstadoGestion {
    ACTIVA,
    FINALIZADA,
    TODAS;

    public Set<EstadoGestionUad> estados() {
        return switch (this) {
            case ACTIVA -> EnumSet.of(EstadoGestionUad.ACTIVA);
            case FINALIZADA -> EnumSet.of(EstadoGestionUad.FINALIZADA);
            case TODAS -> EnumSet.allOf(EstadoGestionUad.class);
        };
    }
}
