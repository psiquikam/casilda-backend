package co.edu.udea.casilda.dto.response;

import co.edu.udea.casilda.model.entity.ReporteCaso;
import co.edu.udea.casilda.model.entity.TipoIdentificacion;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ReporteRecibidoResponseTest {

    @Test
    void sinPedirContactoNoViajaElContacto() {
        ReporteCaso reporte = new ReporteCaso();
        reporte.setCodigo("CAS-1");
        reporte.setDeseaContacto(false);
        reporte.setContactoCorreo("persona@prueba.test");

        ReporteRecibidoResponse respuesta = ReporteRecibidoResponse.desde(reporte);

        assertTrue(respuesta.anonimo());
        assertNull(respuesta.correo());
        assertEquals("CAS-1", respuesta.codigo());
        assertFalse(respuesta.datosCompletos());
        assertNull(respuesta.documento());
    }

    @Test
    void conNombreApellidoYDocumentoTieneDatosCompletos() {
        ReporteCaso reporte = new ReporteCaso();
        TipoIdentificacion cedula = new TipoIdentificacion();
        cedula.setCodigo("CC");
        reporte.setTipoDocumento(cedula);
        reporte.setNumeroDocumento("100000001");
        reporte.setVictimaPrimerNombre("Persona");
        reporte.setVictimaPrimerApellido("Ficticia");

        ReporteRecibidoResponse respuesta = ReporteRecibidoResponse.desde(reporte);

        assertTrue(respuesta.datosCompletos());
        assertEquals("CC 100000001", respuesta.documento());
        assertEquals("Persona Ficticia", respuesta.personaAfectada());
    }

    @Test
    void devuelveCualEsLaOtraRuta() {
        ReporteCaso reporte = new ReporteCaso();
        reporte.setOtraRuta("Personería");

        assertEquals("Personería", ReporteRecibidoResponse.desde(reporte).otraRuta());
    }
}
