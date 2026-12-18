package co.edu.udea.casilda.config;

import co.edu.udea.casilda.model.entity.Endpoint;
import co.edu.udea.casilda.model.entity.EndpointRole;
import co.edu.udea.casilda.model.entity.Rol;
import co.edu.udea.casilda.repository.EndpointRepository;
import co.edu.udea.casilda.repository.EndpointRoleRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.web.access.intercept.RequestAuthorizationContext;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class DynamicEndpointAuthorizationManagerTest {
    @ParameterizedTest
    @ValueSource(strings = {
            "/atenciones/7/compromisos",
            "/atenciones/7/detalle-pestanas",
            "/atenciones/7/consentimiento-acuerdos"
    })
    void nuevasConsultasDeAtencionUsanRolesDeBaseDeDatos(String path) {
        EndpointRepository endpoints = mock(EndpointRepository.class);
        EndpointRoleRepository roles = mock(EndpointRoleRepository.class);
        Endpoint endpoint = new Endpoint();
        endpoint.setId(1L);
        endpoint.setPath("/atenciones/**");
        endpoint.setHttpMethod("GET");
        EndpointRole permiso = new EndpointRole();
        permiso.setRol(new Rol(1, "PROFESIONAL"));
        when(endpoints.findByActivoTrue()).thenReturn(List.of(endpoint));
        when(roles.findByEndpointId(1L)).thenReturn(List.of(permiso));
        var manager = new DynamicEndpointAuthorizationManager(endpoints, roles);
        var contexto = new RequestAuthorizationContext(new MockHttpServletRequest("GET", path));
        var profesional = new UsernamePasswordAuthenticationToken("profesional", "x",
                List.of(new SimpleGrantedAuthority("ROLE_PROFESIONAL")));
        var usuario = new UsernamePasswordAuthenticationToken("usuario", "x",
                List.of(new SimpleGrantedAuthority("ROLE_USUARIO")));

        assertTrue(manager.check(() -> profesional, contexto).isGranted());
        assertFalse(manager.check(() -> usuario, contexto).isGranted());
        assertFalse(manager.check(() -> null, contexto).isGranted());
        when(roles.findByEndpointId(1L)).thenReturn(List.of());
        assertFalse(manager.check(() -> profesional, contexto).isGranted());
    }

    @Test
    void adminAccedeSinFilasDePermisosYLosDemasRolesSiguenNecesitandolas() {
        EndpointRepository endpoints = mock(EndpointRepository.class);
        when(endpoints.findByActivoTrue()).thenReturn(List.of());
        var manager = new DynamicEndpointAuthorizationManager(endpoints, mock(EndpointRoleRepository.class));
        var contexto = new RequestAuthorizationContext(
                new MockHttpServletRequest("PATCH", "/seguridad/solicitudes-acompanamiento/1/asignacion"));
        var admin = new UsernamePasswordAuthenticationToken("admin", "x",
                List.of(new SimpleGrantedAuthority("ROLE_ADMIN")));
        var coordinador = new UsernamePasswordAuthenticationToken("coordinador", "x",
                List.of(new SimpleGrantedAuthority("ROLE_COORDINADOR")));

        assertTrue(manager.check(() -> admin, contexto).isGranted());
        assertFalse(manager.check(() -> coordinador, contexto).isGranted());
        assertFalse(manager.check(() -> null, contexto).isGranted());
    }

    @Test
    void ultimaCitaUsaPermisosDinamicosDeLaRutaSolicitada() {
        EndpointRepository endpoints = mock(EndpointRepository.class);
        EndpointRoleRepository roles = mock(EndpointRoleRepository.class);
        Endpoint endpoint = new Endpoint();
        endpoint.setId(1L);
        endpoint.setPath("/solicitudes/acompanamiento/{id}/ultima-cita");
        endpoint.setHttpMethod("GET");
        EndpointRole permiso = new EndpointRole();
        permiso.setRol(new Rol(1, "PROFESIONAL"));
        when(endpoints.findByActivoTrue()).thenReturn(List.of(endpoint));
        when(roles.findByEndpointId(1L)).thenReturn(List.of(permiso));
        var manager = new DynamicEndpointAuthorizationManager(endpoints, roles);
        var request = new MockHttpServletRequest("GET", "/solicitudes/acompanamiento/50/ultima-cita");
        var contexto = new RequestAuthorizationContext(request);
        var profesional = new UsernamePasswordAuthenticationToken("profesional", "x",
                List.of(new SimpleGrantedAuthority("ROLE_PROFESIONAL")));
        var usuario = new UsernamePasswordAuthenticationToken("usuario", "x",
                List.of(new SimpleGrantedAuthority("ROLE_USUARIO")));

        assertTrue(manager.check(() -> profesional, contexto).isGranted());
        assertFalse(manager.check(() -> usuario, contexto).isGranted());
        assertFalse(manager.check(() -> null, contexto).isGranted());

        when(roles.findByEndpointId(1L)).thenReturn(List.of());
        assertFalse(manager.check(() -> profesional, contexto).isGranted());
        when(endpoints.findByActivoTrue()).thenReturn(List.of());
        assertFalse(manager.check(() -> profesional, contexto).isGranted());
    }

    @Test
    void esRutaPublicaSoloConRutaActivaMarcadaPublica() {
        EndpointRepository endpoints = mock(EndpointRepository.class);
        Endpoint publica = new Endpoint();
        publica.setId(1L);
        publica.setPath("/uad/noticias-anonimas");
        publica.setHttpMethod("POST");
        publica.setPublico(true);
        Endpoint privada = new Endpoint();
        privada.setId(2L);
        privada.setPath("/uad/noticias/*");
        privada.setHttpMethod("GET");
        privada.setPublico(false);
        when(endpoints.findByActivoTrue()).thenReturn(List.of(publica, privada));
        var manager = new DynamicEndpointAuthorizationManager(endpoints, mock(EndpointRoleRepository.class));

        MockHttpServletRequest nda = new MockHttpServletRequest("POST", "/api/v1/uad/noticias-anonimas");
        nda.setContextPath("/api/v1");
        assertTrue(manager.esRutaPublica(nda));
        assertFalse(manager.esRutaPublica(new MockHttpServletRequest("GET", "/uad/noticias-anonimas")));
        assertFalse(manager.esRutaPublica(new MockHttpServletRequest("GET", "/uad/noticias/abc")));
    }
}
