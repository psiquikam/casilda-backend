package co.edu.udea.casilda.config;

import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetailsService;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** T3 (entrega 4 UAD): un token inválido se ignora en rutas públicas y sigue dando 401 en las demás. */
class JwtAuthenticationFilterTest {

    private final JwtService jwt = mock(JwtService.class);
    private final DynamicEndpointAuthorizationManager autorizacion = mock(DynamicEndpointAuthorizationManager.class);
    private final JwtAuthenticationFilter filtro = new JwtAuthenticationFilter(jwt, mock(UserDetailsService.class), autorizacion);

    @AfterEach
    void limpiar() {
        SecurityContextHolder.clearContext();
    }

    private MockHttpServletRequest peticion(final String authorization) {
        final MockHttpServletRequest r = new MockHttpServletRequest("POST", "/uad/noticias-anonimas");
        r.addHeader("Authorization", authorization);
        return r;
    }

    @Test
    void tokenInvalidoEnRutaPublicaSeIgnora() throws Exception {
        when(jwt.extractUsername(anyString())).thenThrow(new RuntimeException("vencido"));
        when(autorizacion.esRutaPublica(any())).thenReturn(true);
        final FilterChain cadena = mock(FilterChain.class);
        final MockHttpServletResponse respuesta = new MockHttpServletResponse();
        filtro.doFilter(peticion("Bearer x.y.z"), respuesta, cadena);
        verify(cadena).doFilter(any(), any());
        assertEquals(200, respuesta.getStatus());
        assertNull(SecurityContextHolder.getContext().getAuthentication());
    }

    @Test
    void cabeceraSinBearerEnRutaPublicaSeIgnora() throws Exception {
        when(autorizacion.esRutaPublica(any())).thenReturn(true);
        final FilterChain cadena = mock(FilterChain.class);
        filtro.doFilter(peticion("Basic abc"), new MockHttpServletResponse(), cadena);
        verify(cadena).doFilter(any(), any());
    }

    @Test
    void tokenInvalidoEnRutaPrivadaDa401() throws Exception {
        when(jwt.extractUsername(anyString())).thenThrow(new RuntimeException("vencido"));
        when(autorizacion.esRutaPublica(any())).thenReturn(false);
        final FilterChain cadena = mock(FilterChain.class);
        final MockHttpServletResponse respuesta = new MockHttpServletResponse();
        filtro.doFilter(peticion("Bearer x.y.z"), respuesta, cadena);
        verify(cadena, never()).doFilter(any(), any());
        assertEquals(401, respuesta.getStatus());
    }

    /** Otras rutas públicas (p. ej. POST /reportes) mantienen el 401: una sesión vencida no debe volverse reporte anónimo. */
    @Test
    void tokenInvalidoEnRutaPublicaFueraDeUadDa401() throws Exception {
        when(jwt.extractUsername(anyString())).thenThrow(new RuntimeException("vencido"));
        when(autorizacion.esRutaPublica(any())).thenReturn(true);
        final MockHttpServletRequest r = new MockHttpServletRequest("POST", "/reportes");
        r.addHeader("Authorization", "Bearer x.y.z");
        final FilterChain cadena = mock(FilterChain.class);
        final MockHttpServletResponse respuesta = new MockHttpServletResponse();
        filtro.doFilter(r, respuesta, cadena);
        verify(cadena, never()).doFilter(any(), any());
        assertEquals(401, respuesta.getStatus());
    }
}
