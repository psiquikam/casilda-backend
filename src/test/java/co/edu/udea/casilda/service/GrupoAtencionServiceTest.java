package co.edu.udea.casilda.service;

import co.edu.udea.casilda.model.entity.Caso;
import co.edu.udea.casilda.model.entity.LugarOcurrencia;
import co.edu.udea.casilda.model.entity.PresuntoAgresor;
import co.edu.udea.casilda.model.entity.VinculoUdeA;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class GrupoAtencionServiceTest {

    private static final int ESTUDIANTE = 1;
    private static final int EGRESADO = 3;
    private static final int EXTERNO = 14;
    private static final int CAMPUS = 1;
    private static final int VIRTUAL = 3;
    private static final int FUERA = 4;

    private final GrupoAtencionService servicio = new GrupoAtencionService();

    @Test
    void calculaLosGruposQueLaMatrizDefine() {
        assertEquals("Grupo 3", servicio.calcular(caso(EXTERNO, EXTERNO, FUERA, false)));
        assertEquals("Grupo 5", servicio.calcular(caso(ESTUDIANTE, EXTERNO, FUERA, true)));
        assertEquals("Grupo 6", servicio.calcular(caso(EXTERNO, ESTUDIANTE, CAMPUS, false)));
        assertEquals("Grupo 6", servicio.calcular(caso(EXTERNO, ESTUDIANTE, FUERA, true)));
    }

    @Test
    void noAsignaGrupoSiNoEstaDefinidoOHayDudas() {
        assertNull(servicio.calcular(caso(ESTUDIANTE, ESTUDIANTE, CAMPUS, true)));
        assertNull(servicio.calcular(caso(EGRESADO, EXTERNO, FUERA, true)));
        assertNull(servicio.calcular(caso(EXTERNO, ESTUDIANTE, VIRTUAL, false)));
        assertNull(servicio.calcular(new Caso()));
    }

    private static Caso caso(final int victima, final int agresor, final int lugar, final boolean misional) {
        final Caso caso = new Caso();
        caso.setVinculoUdeA(vinculo(victima));
        final PresuntoAgresor presunto = new PresuntoAgresor();
        presunto.setVinculoUdeA(vinculo(agresor));
        caso.setPresuntosAgresores(List.of(presunto));
        final LugarOcurrencia sitio = new LugarOcurrencia();
        sitio.setId(lugar);
        caso.setLugarOcurrencia(sitio);
        caso.setHechoViolenciaOcurrioActividadesMisionales(misional);
        return caso;
    }

    private static VinculoUdeA vinculo(final int id) {
        final VinculoUdeA vinculo = new VinculoUdeA();
        vinculo.setId(id);
        return vinculo;
    }
}
