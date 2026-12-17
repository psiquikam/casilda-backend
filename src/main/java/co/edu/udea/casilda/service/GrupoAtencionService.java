package co.edu.udea.casilda.service;

import co.edu.udea.casilda.model.entity.Caso;
import co.edu.udea.casilda.model.entity.PresuntoAgresor;
import co.edu.udea.casilda.model.entity.VinculoUdeA;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Set;

/**
 * Grupo de atención (matriz VBG §9). La matriz define los grupos 3, 5 y 6; los grupos 1, 2 y 4 comparten una
 * sola descripción y quedan sin calcular hasta que negocio entregue la tabla de decisión. Ante cualquier dato
 * faltante o dudoso (egresado, contratista, «otro», entorno virtual) no se asigna grupo.
 *
 * <p>El grupo se guarda en el caso (entero 1 a 6, nulo si está pendiente) y se recalcula cada vez que se guarda
 * una pestaña, salvo que se haya asignado a mano mientras negocio entrega la tabla completa.</p>
 */
@Service
public class GrupoAtencionService {

    /** Ids de {@code vinculoudea}: estudiantes, personal administrativo y docentes. */
    private static final Set<Integer> UNIVERSITARIOS = Set.of(1, 2, 5, 6, 7, 8, 11);
    private static final int EXTERNO = 14;
    /** Ids de {@code lugarocurrencia}; el entorno virtual (3) no es ni dentro ni fuera. */
    private static final Set<Integer> CAMPUS = Set.of(1, 2);
    private static final int FUERA = 4;

    private enum Vinculo { UNIVERSITARIO, EXTERNO, INDETERMINADO }

    /** Grupos que existen en la matriz. */
    public static final int GRUPO_MINIMO = 1;
    public static final int GRUPO_MAXIMO = 6;

    /**
     * Guarda en el caso el grupo calculado, salvo que alguien lo haya asignado a mano. Nunca interrumpe el
     * guardado del expediente: si el cálculo falla, el grupo queda pendiente (nulo).
     */
    public void refrescar(final Caso caso) {
        if (Boolean.TRUE.equals(caso.getGrupoAtencionManual())) {
            return;
        }
        try {
            caso.setGrupoAtencionVbg(numero(calcular(caso)));
        } catch (RuntimeException ex) {
            caso.setGrupoAtencionVbg(null);
        }
    }

    /** Asigna a mano un grupo del 1 al 6, o devuelve el caso al cálculo automático si {@code grupo} es nulo. */
    public void asignarManual(final Caso caso, final Integer grupo) {
        if (grupo == null) {
            caso.setGrupoAtencionManual(Boolean.FALSE);
            refrescar(caso);
            return;
        }
        if (grupo < GRUPO_MINIMO || grupo > GRUPO_MAXIMO) {
            throw new IllegalArgumentException("El grupo de atención debe estar entre 1 y 6.");
        }
        caso.setGrupoAtencionManual(Boolean.TRUE);
        caso.setGrupoAtencionVbg(grupo);
    }

    /** Lo que se muestra: el guardado o, si el caso es anterior a esta columna, el calculado. */
    public String etiqueta(final Caso caso) {
        if (caso.getGrupoAtencionVbg() != null) {
            return "Grupo " + caso.getGrupoAtencionVbg();
        }
        return Boolean.TRUE.equals(caso.getGrupoAtencionManual()) ? null : calcular(caso);
    }

    private static Integer numero(final String etiqueta) {
        return etiqueta == null ? null : Integer.valueOf(etiqueta.substring("Grupo ".length()));
    }

    /** «Grupo 3», «Grupo 5», «Grupo 6» o {@code null} si no se puede determinar. */
    public String calcular(final Caso caso) {
        final Boolean misional = caso.getHechoViolenciaOcurrioActividadesMisionales();
        final Integer lugar = caso.getLugarOcurrencia() == null ? null : caso.getLugarOcurrencia().getId();
        final Vinculo victima = vinculo(caso.getVinculoUdeA());
        final Vinculo agresor = agresores(caso.getPresuntosAgresores());
        final boolean enCampus = lugar != null && CAMPUS.contains(lugar);

        if (victima == Vinculo.EXTERNO && agresor == Vinculo.EXTERNO
                && Boolean.FALSE.equals(misional) && lugar != null && lugar == FUERA) {
            return "Grupo 3";
        }
        if (victima == Vinculo.UNIVERSITARIO && agresor == Vinculo.EXTERNO && Boolean.TRUE.equals(misional)) {
            return "Grupo 5";
        }
        if (victima == Vinculo.EXTERNO && agresor == Vinculo.UNIVERSITARIO
                && (enCampus || Boolean.TRUE.equals(misional))) {
            return "Grupo 6";
        }
        return null;
    }

    private static Vinculo vinculo(final VinculoUdeA vinculo) {
        if (vinculo == null || vinculo.getId() == null) {
            return Vinculo.INDETERMINADO;
        }
        if (vinculo.getId() == EXTERNO) {
            return Vinculo.EXTERNO;
        }
        return UNIVERSITARIOS.contains(vinculo.getId()) ? Vinculo.UNIVERSITARIO : Vinculo.INDETERMINADO;
    }

    /** Basta un agresor universitario; solo es externo si todos lo son. */
    private static Vinculo agresores(final List<PresuntoAgresor> agresores) {
        if (agresores == null || agresores.isEmpty()) {
            return Vinculo.INDETERMINADO;
        }
        final List<Vinculo> vinculos = agresores.stream().map(a -> vinculo(a.getVinculoUdeA())).toList();
        if (vinculos.contains(Vinculo.UNIVERSITARIO)) {
            return Vinculo.UNIVERSITARIO;
        }
        return vinculos.stream().allMatch(v -> v == Vinculo.EXTERNO) ? Vinculo.EXTERNO : Vinculo.INDETERMINADO;
    }
}
