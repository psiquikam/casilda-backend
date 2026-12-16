package co.edu.udea.casilda.service.uad;

import co.edu.udea.casilda.exception.UadException;
import co.edu.udea.casilda.model.enums.uad.EquipoUad;
import co.edu.udea.casilda.repository.UsuarioRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** Roles UAD de la entrega 4 (P2): ADMIN como ambos equipos, coordinación de solo lectura. */
class UadUsuarioActualTest {

    private final UsuarioRepository usuarios = mock(UsuarioRepository.class);
    private final UadUsuarioActual usuarioActual = new UadUsuarioActual(usuarios);

    private void sesion(final String... roles) {
        when(usuarios.findByEmailIgnoreCase(any())).thenReturn(Optional.empty());
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("persona@udea.edu.co", null, AuthorityUtils.createAuthorityList(roles)));
    }

    @AfterEach
    void limpiar() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void adminActuaComoAmbosEquiposConLecturaGlobal() {
        sesion("ROLE_ADMIN");
        final UadUsuarioActual.Actor a = usuarioActual.conEquipo();
        assertEquals(List.of(EquipoUad.EQUIPO_3, EquipoUad.EQUIPO_4), a.equipos());
        assertTrue(a.admin());
        assertTrue(a.lecturaGlobal());
        assertFalse(a.coordinacion());
        assertNull(a.equipoPrincipal());
    }

    @Test
    void coordinacionLeePeroNoEscribe() {
        sesion("ROLE_UAD_COORDINACION");
        final UadUsuarioActual.Actor a = usuarioActual.paraLectura();
        assertTrue(a.lecturaGlobal());
        assertFalse(a.puedeEscribir());
        final UadException e = assertThrows(UadException.class, usuarioActual::conEquipo);
        assertEquals(HttpStatus.FORBIDDEN, e.getStatus());
        assertEquals("SIN_PERMISO", e.getCodigo());
    }

    @Test
    void sinRolUadNoLeeNiEscribe() {
        sesion("ROLE_USUARIO");
        assertEquals("SIN_EQUIPO_UAD", assertThrows(UadException.class, usuarioActual::paraLectura).getCodigo());
        assertEquals("SIN_EQUIPO_UAD", assertThrows(UadException.class, usuarioActual::conEquipo).getCodigo());
    }

    @Test
    void equipoFirmaConSuEquipoYNoTieneLecturaGlobal() {
        sesion("ROLE_UAD_EQUIPO_4");
        final UadUsuarioActual.Actor a = usuarioActual.paraLectura();
        assertEquals(EquipoUad.EQUIPO_4, a.equipoPrincipal());
        assertFalse(a.lecturaGlobal());
    }
}
