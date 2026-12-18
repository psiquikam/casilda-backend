package co.edu.udea.casilda.service.seguridad;

import co.edu.udea.casilda.model.enums.seguridad.PerfilSeguridad;
import co.edu.udea.casilda.repository.UsuarioRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;

class SeguridadUsuarioActualTest {

    @AfterEach
    void limpiarContexto() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void adminTienePrecedenciaSobreLosDemasRolesDeSeguridad() {
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                "admin@udea.edu.co", "x",
                List.of(new SimpleGrantedAuthority("ROLE_SPB_CENTRAL"),
                        new SimpleGrantedAuthority("ROLE_ADMIN"))));

        SeguridadUsuarioActual usuarios = new SeguridadUsuarioActual(mock(UsuarioRepository.class));

        assertEquals(PerfilSeguridad.ADMIN, usuarios.actual().perfil());
    }
}
