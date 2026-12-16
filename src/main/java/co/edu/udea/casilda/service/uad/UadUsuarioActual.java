package co.edu.udea.casilda.service.uad;

import co.edu.udea.casilda.exception.UadException;
import co.edu.udea.casilda.model.entity.Usuario;
import co.edu.udea.casilda.model.enums.uad.EquipoUad;
import co.edu.udea.casilda.repository.UsuarioRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Equipos UAD del usuario autenticado, leídos de sus authorities ({@code ROLE_UAD_EQUIPO_3},
 * {@code ROLE_UAD_EQUIPO_4}, {@code ROLE_UAD_COORDINACION}, {@code ROLE_ADMIN}). Nunca se aceptan desde el cliente.
 *
 * <p>Decisión P2 del 2026-12-15 (amplía el catálogo de roles §1, pendiente de ratificación jurídica, D-UAD-03):
 * ADMIN actúa como ambos equipos y tiene lectura global; la coordinación tiene lectura global sin escritura.</p>
 */
@Component
@RequiredArgsConstructor
public class UadUsuarioActual {

    public static final String ROL_EQUIPO_3 = "ROLE_UAD_EQUIPO_3";
    public static final String ROL_EQUIPO_4 = "ROLE_UAD_EQUIPO_4";
    public static final String ROL_COORDINACION = "ROLE_UAD_COORDINACION";
    public static final String ROL_ADMIN = "ROLE_ADMIN";
    static final String SOLO_CONSULTA = "Su rol es de solo consulta.";

    private final UsuarioRepository usuarioRepository;

    public record Actor(String email, String nombre, List<EquipoUad> equipos, boolean coordinacion, boolean admin) {

        public Actor(final String email, final String nombre, final List<EquipoUad> equipos, final boolean coordinacion) {
            this(email, nombre, equipos, coordinacion, false);
        }

        /** Equipo con el que se firman los eventos: el único que tiene; si tiene ambos (ADMIN), ninguno. */
        public EquipoUad equipoPrincipal() {
            return equipos.size() == 1 ? equipos.get(0) : null;
        }

        /** ADMIN y coordinación leen todo el módulo, sin filtro de competencia ni de estado de la gestión. */
        public boolean lecturaGlobal() {
            return admin || coordinacion;
        }

        /** Puede escribir: tiene al menos un equipo (ADMIN cuenta como ambos). */
        public boolean puedeEscribir() {
            return !equipos.isEmpty();
        }
    }

    public Actor actual() {
        final Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || auth instanceof AnonymousAuthenticationToken) {
            throw new UadException(HttpStatus.UNAUTHORIZED, "SIN_SESION", "Inicie sesión para continuar.");
        }
        final Set<String> autoridades = auth.getAuthorities().stream().map(GrantedAuthority::getAuthority).collect(Collectors.toSet());
        final boolean admin = autoridades.contains(ROL_ADMIN);
        final List<EquipoUad> equipos = new ArrayList<>();
        if (admin || autoridades.contains(ROL_EQUIPO_3)) equipos.add(EquipoUad.EQUIPO_3);
        if (admin || autoridades.contains(ROL_EQUIPO_4)) equipos.add(EquipoUad.EQUIPO_4);
        final String nombre = usuarioRepository.findByEmailIgnoreCase(auth.getName()).map(Usuario::getNombre).orElse(auth.getName());
        return new Actor(auth.getName(), nombre, List.copyOf(equipos), autoridades.contains(ROL_COORDINACION), admin);
    }

    /** Actor que puede escribir (equipo o ADMIN). Coordinación: 403 {@code SIN_PERMISO}; otros: 403 {@code SIN_EQUIPO_UAD}. */
    public Actor conEquipo() {
        final Actor actor = actual();
        if (!actor.puedeEscribir()) {
            if (actor.coordinacion()) {
                throw new UadException(HttpStatus.FORBIDDEN, "SIN_PERMISO", "Su rol es de solo consulta en el módulo UAD.");
            }
            throw new UadException(HttpStatus.FORBIDDEN, "SIN_EQUIPO_UAD", "Su usuario no tiene un equipo UAD asignado.");
        }
        return actor;
    }

    /** Actor que puede leer: con equipo o con lectura global; si no, 403 {@code SIN_EQUIPO_UAD}. */
    public Actor paraLectura() {
        final Actor actor = actual();
        if (!actor.puedeEscribir() && !actor.lecturaGlobal()) {
            throw new UadException(HttpStatus.FORBIDDEN, "SIN_EQUIPO_UAD", "Su usuario no tiene un equipo UAD asignado.");
        }
        return actor;
    }
}
