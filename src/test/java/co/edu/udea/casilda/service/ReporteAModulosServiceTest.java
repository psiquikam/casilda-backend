package co.edu.udea.casilda.service;

import co.edu.udea.casilda.model.entity.ReporteCaso;
import co.edu.udea.casilda.model.entity.RutaActivacion;
import co.edu.udea.casilda.model.entity.SolicitudAtencion;
import co.edu.udea.casilda.model.entity.seguridad.SolicitudSeguridad;
import co.edu.udea.casilda.model.enums.seguridad.PerfilSeguridad;
import co.edu.udea.casilda.repository.ReporteCasoRepository;
import co.edu.udea.casilda.repository.seguridad.SolicitudSeguridadRepository;
import co.edu.udea.casilda.service.seguridad.HistorialSeguridadService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ReporteAModulosServiceTest {

    private final ReportesRecibidosService recibidos = mock(ReportesRecibidosService.class);
    private final BandejaAphService aph = mock(BandejaAphService.class);
    private final SolicitudSeguridadRepository seguridad = mock(SolicitudSeguridadRepository.class);
    private final ReporteAModulosService servicio = new ReporteAModulosService(
            mock(ReporteCasoRepository.class), recibidos, aph, seguridad, mock(HistorialSeguridadService.class));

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
        verify(seguridad, never()).save(any());
    }

    @Test
    void laRutaSeguridadMarcaLaSolicitudComoRecibidaPorSpyb() {
        final ReporteCaso reporte = reporteConRuta("SEGURIDAD_PERSONAS_BIENES");
        final SolicitudAtencion solicitud = new SolicitudAtencion();
        solicitud.setId(7L);
        reporte.setSolicitud(solicitud);
        when(seguridad.findBySolicitudId(7L)).thenReturn(Optional.empty());

        servicio.remitirSegunRuta(reporte);

        final ArgumentCaptor<SolicitudSeguridad> guardada = ArgumentCaptor.forClass(SolicitudSeguridad.class);
        verify(seguridad).save(guardada.capture());
        assertEquals(PerfilSeguridad.REPORTE, guardada.getValue().getRegistradaPor());
        assertEquals("Reporte CAS-1", guardada.getValue().getNombreRegistro());
        verify(aph, never()).recibirDeReporte(any());
    }

    @Test
    void sinSolicitudNoHayNadaQueEnviarASeguridad() {
        servicio.remitirSegunRuta(reporteConRuta("SEGURIDAD_PERSONAS_BIENES"));

        verify(seguridad, never()).save(any());
    }

    @Test
    void siYaEstabaEnSeguridadNoSeDuplica() {
        final ReporteCaso reporte = reporteConRuta("SEGURIDAD_PERSONAS_BIENES");
        final SolicitudAtencion solicitud = new SolicitudAtencion();
        solicitud.setId(7L);
        reporte.setSolicitud(solicitud);
        when(seguridad.findBySolicitudId(7L)).thenReturn(Optional.of(new SolicitudSeguridad()));

        servicio.remitirSegunRuta(reporte);

        verify(seguridad, never()).save(any());
    }

    @Test
    void lasRutasSinModuloNoCreanNada() {
        for (final String codigo : new String[] {"URC", "DEFENSA_TECNICA", "AMENAZA", "PROTECCION_ACADEMICA"}) {
            servicio.remitirSegunRuta(reporteConRuta(codigo));
        }

        verify(aph, never()).recibirDeReporte(any());
        verify(seguridad, never()).save(any());
    }
}
