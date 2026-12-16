package co.edu.udea.casilda.dto.response;

import co.edu.udea.casilda.model.entity.ReporteCaso;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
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
    }
}
