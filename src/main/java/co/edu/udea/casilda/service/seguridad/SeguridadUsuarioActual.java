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
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Usuario SPyB en sesión. El perfil sale de los roles del token, nunca del cuerpo de la petición. Si tiene
 * varios roles se toma el de mayor alcance: ADMIN, analista, coordinación y Central.
 */
@Component
@RequiredArgsConstructor
public class SeguridadUsuarioActual {

    private static final Map<String, PerfilSeguridad> ROLES = new LinkedHashMap<>();

    static {
        ROLES.put("ROLE_ADMIN", PerfilSeguridad.ADMIN);
        ROLES.put("ROLE_SPB_ANALISTA", PerfilSeguridad.ANALISTA);
        ROLES.put("ROLE_SPB_COORDINACION", PerfilSeguridad.COORDINACION);
        ROLES.put("ROLE_SPB_CENTRAL", PerfilSeguridad.CENTRAL);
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
        final Authentication auth = autenticacion();
        final Set<String> autoridades = autoridades(auth);
        final PerfilSeguridad perfil = ROLES.entrySet().stream()
                .filter(e -> autoridades.contains(e.getKey()))
                .map(Map.Entry::getValue)
                .findFirst()
                .orElseThrow(() -> new AccesoDenegadoException("Su usuario no tiene un rol de Seguridad."));
        return new Actor(auth.getName(), nombre(auth), perfil);
    }

    /**
     * Actor si la sesión tiene un rol {@code SPB_*}. ADMIN sin rol SPyB no cuenta: así una solicitud que radica
     * ADMIN desde el Equipo de Atención no se marca como SPyB.
     */
    public Optional<Actor> spyb() {
        final Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || auth instanceof AnonymousAuthenticationToken) {
            return Optional.empty();
        }
        final Set<String> autoridades = autoridades(auth);
        return ROLES.entrySet().stream()
                .filter(e -> e.getValue() != PerfilSeguridad.ADMIN && autoridades.contains(e.getKey()))
                .map(Map.Entry::getValue)
                .findFirst()
                .map(perfil -> new Actor(auth.getName(), nombre(auth), perfil));
    }

    /** Actor ADMIN, para lo que ADMIN hace dentro del módulo de Seguridad. */
    public Optional<Actor> admin() {
        final Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || auth instanceof AnonymousAuthenticationToken
                || !autoridades(auth).contains("ROLE_ADMIN")) {
            return Optional.empty();
        }
        return Optional.of(new Actor(auth.getName(), nombre(auth), PerfilSeguridad.ADMIN));
    }

    private static Authentication autenticacion() {
        final Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || auth instanceof AnonymousAuthenticationToken) {
            throw new AuthenticationCredentialsNotFoundException("Inicie sesión para continuar.");
        }
        return auth;
    }

    private static Set<String> autoridades(final Authentication auth) {
        return auth.getAuthorities().stream().map(GrantedAuthority::getAuthority).collect(Collectors.toSet());
    }

    private String nombre(final Authentication auth) {
        return usuarioRepository.findByEmailIgnoreCase(auth.getName()).map(Usuario::getNombre).orElse(auth.getName());
    }
}
