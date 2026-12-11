package co.edu.udea.casilda.service.seguridad;

import co.edu.udea.casilda.exception.AccesoDenegadoException;
import co.edu.udea.casilda.model.entity.Usuario;
import co.edu.udea.casilda.model.enums.seguridad.PerfilSeguridad;
import co.edu.udea.casilda.repository.UsuarioRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Usuario SPyB en sesión. El perfil sale de los roles del token, nunca del cuerpo de la petición. Si tiene
 * varios roles SPyB se toma el de mayor alcance: analista, coordinación, Central y, por último, ADMIN.
 */
@Component
@RequiredArgsConstructor
public class SeguridadUsuarioActual {

    private static final Map<String, PerfilSeguridad> ROLES = new LinkedHashMap<>();

    static {
        ROLES.put("ROLE_SPB_ANALISTA", PerfilSeguridad.ANALISTA);
        ROLES.put("ROLE_SPB_COORDINACION", PerfilSeguridad.COORDINACION);
        ROLES.put("ROLE_SPB_CENTRAL", PerfilSeguridad.CENTRAL);
        ROLES.put("ROLE_ADMIN", PerfilSeguridad.ADMIN);
    }

    private final UsuarioRepository usuarioRepository;

    /**
     * @param email  usuario de la sesión; coincide con {@code created_by} de lo que registra.
     * @param nombre nombre para el historial.
     */
    public record Actor(String email, String nombre, PerfilSeguridad perfil) {

        /** Analista, coordinación y ADMIN ven todas las actuaciones; la Central, solo las suyas. */
        public boolean veTodo() {
            return perfil != PerfilSeguridad.CENTRAL;
        }
    }

    public Actor actual() {
        final Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || auth instanceof AnonymousAuthenticationToken) {
            throw new AuthenticationCredentialsNotFoundException("Inicie sesión para continuar.");
        }
        final Set<String> autoridades = auth.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority).collect(Collectors.toSet());
        final PerfilSeguridad perfil = ROLES.entrySet().stream()
                .filter(e -> autoridades.contains(e.getKey()))
                .map(Map.Entry::getValue)
                .findFirst()
                .orElseThrow(() -> new AccesoDenegadoException("Su usuario no tiene un rol de Seguridad."));
        final String nombre = usuarioRepository.findByEmailIgnoreCase(auth.getName())
                .map(Usuario::getNombre).orElse(auth.getName());
        return new Actor(auth.getName(), nombre, perfil);
    }
}
