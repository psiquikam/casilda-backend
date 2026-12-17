package co.edu.udea.casilda.service;

import co.edu.udea.casilda.model.entity.ReporteCaso;
import co.edu.udea.casilda.model.entity.RutaActivacion;
import co.edu.udea.casilda.repository.ReporteCasoRepository;
import org.junit.jupiter.api.Test;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

class ReporteAModulosServiceTest {

    private final BandejaAphService aph = mock(BandejaAphService.class);
    private final ReporteAModulosService servicio = new ReporteAModulosService(mock(ReporteCasoRepository.class), aph);

    private static ReporteCaso reporteConRuta(final String codigoRuta) {
        final RutaActivacion ruta = new RutaActivacion();
        ruta.setCodigo(codigoRuta);
        final ReporteCaso reporte = new ReporteCaso();
        reporte.setCodigo("CAS-1");
        reporte.setRutaActivacion(ruta);
        return reporte;
    }

    @Test
    void laRutaLineaAlmaVaALaBandejaDeAph() {
        final ReporteCaso reporte = reporteConRuta("LINEA_ALMA");

        servicio.remitirSegunRuta(reporte);

        verify(aph).recibirDeReporte(reporte);
    }

    @Test
    void lasDemasRutasNoCreanNada() {
        for (final String codigo : new String[] {"SEGURIDAD_PERSONAS_BIENES", "URC", "DEFENSA_TECNICA", "AMENAZA"}) {
            servicio.remitirSegunRuta(reporteConRuta(codigo));
        }

        verify(aph, never()).recibirDeReporte(any());
    }
}
