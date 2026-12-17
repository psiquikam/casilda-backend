package co.edu.udea.casilda.service;

import co.edu.udea.casilda.exception.ConflictoEstadoException;
import co.edu.udea.casilda.exception.ResourceNotFoundException;
import co.edu.udea.casilda.model.entity.ReporteCaso;
import co.edu.udea.casilda.model.entity.SolicitudAtencion;
import co.edu.udea.casilda.model.entity.TipoIdentificacion;
import co.edu.udea.casilda.repository.ReporteCasoRepository;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ReportesRecibidosServiceTest {

    private final ReporteCasoRepository reportes = mock(ReporteCasoRepository.class);
    private final SolicitudAcompanamientoService solicitudes = mock(SolicitudAcompanamientoService.class);
    private final ReportesRecibidosService servicio = new ReportesRecibidosService(reportes, solicitudes);

    private static ReporteCaso completo() {
        ReporteCaso reporte = new ReporteCaso();
        reporte.setCodigo("CAS-1");
        reporte.setTipoDocumento(new TipoIdentificacion());
        reporte.setNumeroDocumento("100000001");
        reporte.setVictimaPrimerNombre("Persona");
        reporte.setVictimaPrimerApellido("Ficticia");
        return reporte;
    }

    @Test
    void convierteUnReporteCompletoEnSolicitudUnaSolaVez() {
        ReporteCaso reporte = completo();
        SolicitudAtencion solicitud = new SolicitudAtencion();
        solicitud.setId(9L);
        when(reportes.bloquearPorCodigo("CAS-1")).thenReturn(Optional.of(reporte));
        when(solicitudes.crearDesdeReporte(reporte)).thenReturn(solicitud);

        assertEquals(9L, servicio.convertirEnSolicitud("CAS-1"));
        assertSame(solicitud, reporte.getSolicitud());
        assertThrows(ConflictoEstadoException.class, () -> servicio.convertirEnSolicitud("CAS-1"));
    }

    @Test
    void unReporteIncompletoNoSePuedeConvertir() {
        when(reportes.bloquearPorCodigo("CAS-2")).thenReturn(Optional.of(new ReporteCaso()));

        assertThrows(ConflictoEstadoException.class, () -> servicio.convertirEnSolicitud("CAS-2"));
        verify(solicitudes, never()).crearDesdeReporte(any());
    }

    @Test
    void unCodigoInexistenteNoSeEncuentra() {
        when(reportes.bloquearPorCodigo("CAS-X")).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class, () -> servicio.convertirEnSolicitud("CAS-X"));
    }
}
