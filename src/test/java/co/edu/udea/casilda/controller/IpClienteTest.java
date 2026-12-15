package co.edu.udea.casilda.controller;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class IpClienteTest {

    @Test
    void usaLaPrimeraIpReenviadaPorElProxy() {
        final MockHttpServletRequest req = new MockHttpServletRequest();
        req.addHeader("X-Forwarded-For", "203.0.113.9, 10.0.0.2");
        req.setRemoteAddr("10.0.0.2");
        assertEquals("203.0.113.9", IpCliente.de(req));
    }

    @Test
    void sinProxyUsaLaDelSocket() {
        final MockHttpServletRequest req = new MockHttpServletRequest();
        req.setRemoteAddr("198.51.100.4");
        assertEquals("198.51.100.4", IpCliente.de(req));
    }

    @Test
    void unEncabezadoDemasiadoLargoSeIgnora() {
        final MockHttpServletRequest req = new MockHttpServletRequest();
        req.addHeader("X-Forwarded-For", "x".repeat(80));
        req.setRemoteAddr("198.51.100.4");
        assertEquals("198.51.100.4", IpCliente.de(req));
        final MockHttpServletRequest sin = new MockHttpServletRequest();
        sin.setRemoteAddr(null);
        assertNull(IpCliente.de(sin));
    }
}
