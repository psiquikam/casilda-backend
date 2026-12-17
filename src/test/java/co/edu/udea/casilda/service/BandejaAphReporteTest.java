package co.edu.udea.casilda.service;

import co.edu.udea.casilda.model.entity.ReporteCaso;
import co.edu.udea.casilda.model.entity.TipoIdentificacion;
import co.edu.udea.casilda.model.entity.AtencionAlmaAph;
import co.edu.udea.casilda.repository.AtencionAlmaAphRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class BandejaAphReporteTest {

    private final BandejaAphService servicio = new BandejaAphService(null, null, null, null, null);

    @Test
    void unReporteAnonimoNoSeRemiteALineaAlma() {
        assertTrue(servicio.recibirDeReporte(new ReporteCaso()).isEmpty());
    }

    @Test
    void sinCelularValidoNoSeRemite() {
        final ReporteCaso reporte = new ReporteCaso();
        reporte.setTipoDocumento(new TipoIdentificacion());
        reporte.setNumeroDocumento("100000001");
        reporte.setVictimaPrimerNombre("Persona");
        reporte.setVictimaPrimerApellido("Ficticia");
        reporte.setContactoWhatsapp("12");

        assertTrue(servicio.recibirDeReporte(reporte).isEmpty());
    }

    @Test
    void conSoloCorreoSeRemiteSinCelular() {
        AtencionAlmaService atencionService = mock(AtencionAlmaService.class);
        AtencionAlmaAphRepository atenciones = mock(AtencionAlmaAphRepository.class);
        when(atencionService.generarCodigo(any())).thenReturn("ALMA-2026-000001");
        BandejaAphService conDependencias = new BandejaAphService(atencionService, atenciones,
                mock(NamedParameterJdbcTemplate.class), new ObjectMapper(), null);
        ReporteCaso reporte = new ReporteCaso();
        reporte.setCodigo("CAS-1");
        reporte.setTipoDocumento(new TipoIdentificacion());
        reporte.setNumeroDocumento("100000001");
        reporte.setVictimaPrimerNombre("Persona");
        reporte.setVictimaPrimerApellido("Ficticia");
        reporte.setDescripcionHechos("Relato de prueba");
        reporte.setContactoCorreo("persona@prueba.test");

        assertEquals("ALMA-2026-000001", conDependencias.recibirDeReporte(reporte).orElseThrow());

        ArgumentCaptor<AtencionAlmaAph> guardada = ArgumentCaptor.forClass(AtencionAlmaAph.class);
        verify(atenciones).saveAndFlush(guardada.capture());
        assertFalse(guardada.getValue().getDatos().path("persona").has("telefonoPrincipal"));
        assertEquals("persona@prueba.test",
                guardada.getValue().getDatos().path("persona").path("correoPersonal").asText());
        assertTrue(AtencionAlmaService.seContactaPorCorreo(guardada.getValue().getDatos()));
        assertTrue(reporte.getRemitidoLineaAlma());
    }
}
