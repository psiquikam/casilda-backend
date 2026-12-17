package co.edu.udea.casilda.service;

import co.edu.udea.casilda.model.entity.ReporteCaso;
import co.edu.udea.casilda.model.entity.SolicitudAtencion;
import co.edu.udea.casilda.model.entity.TipoIdentificacion;
import co.edu.udea.casilda.repository.ReporteCasoRepository;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ReportesRecibidosServiceTest {

    private final SolicitudAcompanamientoService solicitudes = mock(SolicitudAcompanamientoService.class);
    private final ReportesRecibidosService servicio =
            new ReportesRecibidosService(mock(ReporteCasoRepository.class), solicitudes);

    @Test
    void unReporteAnonimoNoCreaSolicitud() {
        ReporteCaso reporte = new ReporteCaso();

        servicio.radicarSiTieneDatos(reporte);

        assertNull(reporte.getSolicitud());
        verify(solicitudes, never()).crearDesdeReporte(any());
    }

    @Test
    void conDatosCompletosRadicaUnaSolaVez() {
        ReporteCaso reporte = new ReporteCaso();
        reporte.setTipoDocumento(new TipoIdentificacion());
        reporte.setNumeroDocumento("100000001");
        reporte.setVictimaPrimerNombre("Persona");
        reporte.setVictimaPrimerApellido("Ficticia");
        SolicitudAtencion solicitud = new SolicitudAtencion();
        when(solicitudes.crearDesdeReporte(reporte)).thenReturn(solicitud);

        servicio.radicarSiTieneDatos(reporte);
        servicio.radicarSiTieneDatos(reporte);

        assertSame(solicitud, reporte.getSolicitud());
        verify(solicitudes, times(1)).crearDesdeReporte(reporte);
    }
}
