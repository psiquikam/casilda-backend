package co.edu.udea.casilda.service;

import co.edu.udea.casilda.dto.response.MaestroDTO;
import co.edu.udea.casilda.model.entity.RutaActivacion;
import co.edu.udea.casilda.repository.RutaActivacionRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MaestroRutasActivacionTest {

    @Mock
    private RutaActivacionRepository rutas;
    @InjectMocks
    private MaestroService service;

    @Test
    void elReporteNoOfreceLasRutasPropiasDeEquipoDeAtencionNiLasInactivas() {
        when(rutas.findAll()).thenReturn(List.of(
                ruta(1, "UAD_3_4", "UAD 3 y 4", true),
                ruta(9, "NO_DECISION", "No he tomado una decisión", true),
                ruta(10, "NO_APLICA", "No aplica", true),
                ruta(11, "OTRAS", "Otras", true),
                ruta(12, "EA_FISCALIA", "Fiscalía General de la Nación", true),
                ruta(17, "otras-rutas-internas", "Otra", true),
                ruta(18, "otras-rutas-externas", "Otra", true),
                ruta(19, "VIEJA", "Ruta retirada", false)));

        List<MaestroDTO> resultado = service.obtenerRutasActivacion();

        assertEquals(List.of("UAD_3_4", "NO_APLICA", "OTRAS"), resultado.stream().map(MaestroDTO::getCodigo).toList());
    }

    private static RutaActivacion ruta(final int id, final String codigo, final String nombre, final boolean activo) {
        RutaActivacion ruta = new RutaActivacion();
        ruta.setId(id);
        ruta.setCodigo(codigo);
        ruta.setNombre(nombre);
        ruta.setActivo(activo);
        return ruta;
    }
}
