package co.edu.udea.casilda.service;

import co.edu.udea.casilda.model.entity.ReporteCaso;
import co.edu.udea.casilda.model.entity.TipoIdentificacion;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertTrue;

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
}
