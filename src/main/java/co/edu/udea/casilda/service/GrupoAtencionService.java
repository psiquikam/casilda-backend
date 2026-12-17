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
 * <p>Se calcula al consultar, no se guarda: así cambia con el caso (VBG-09-03) y los casos anteriores quedan
 * clasificados cuando lleguen las reglas que faltan.</p>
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
