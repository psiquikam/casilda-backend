package co.edu.udea.casilda.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.lang.NonNull;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * Autentica con el JWT de {@code Authorization: Bearer}. Un token inválido o vencido responde 401, salvo en una ruta
 * pública ({@code publico = true} en la tabla {@code endpoint}) del módulo UAD: ahí se ignora y la petición sigue sin
 * sesión (T3, entrega 4 UAD), igual que si no hubiera llegado token.
 *
 * <p>Se limita a {@code /uad/} a propósito: otras rutas públicas (p. ej. {@code POST /reportes}) esperan 401 para que
 * una sesión vencida no termine en un reporte anónimo sin dueño.</p>
 */
@Component
@RequiredArgsConstructor
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private final JwtService jwtService;
    private final UserDetailsService userDetailsService;
    private final DynamicEndpointAuthorizationManager autorizacion;

    /** Rutas públicas en las que un token inválido se ignora (T3). */
    static final String PREFIJO_TOKEN_IGNORADO = "/uad/";

    @Override
    protected void doFilterInternal(
            @NonNull HttpServletRequest request,
            @NonNull HttpServletResponse response,
            @NonNull FilterChain filterChain
    ) throws ServletException, IOException {

        final String authHeader = request.getHeader("Authorization");
        if (authHeader == null || authHeader.isBlank()) {
            filterChain.doFilter(request, response);
            return;
        }
        if (!authHeader.startsWith("Bearer ")) {
            rechazarOIgnorar(request, response, filterChain);
            return;
        }

        final String jwt = authHeader.substring(7);
        final String username;

        try {
            username = jwtService.extractUsername(jwt);
        } catch (Exception ex) {
            rechazarOIgnorar(request, response, filterChain);
            return;
        }

        if (username == null || SecurityContextHolder.getContext().getAuthentication() != null) {
            filterChain.doFilter(request, response);
            return;
        }

        try {
            UserDetails userDetails = userDetailsService.loadUserByUsername(username);
            if (!jwtService.isTokenValid(jwt, userDetails)) {
                rechazarOIgnorar(request, response, filterChain);
                return;
            }
            UsernamePasswordAuthenticationToken authToken = new UsernamePasswordAuthenticationToken(
                    userDetails,
                    null,
                    userDetails.getAuthorities()
            );
            authToken.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
            SecurityContextHolder.getContext().setAuthentication(authToken);
        } catch (Exception ex) {
            rechazarOIgnorar(request, response, filterChain);
            return;
        }

        filterChain.doFilter(request, response);
    }

    /** En ruta pública, el token inválido se ignora y se sigue sin sesión; en cualquier otra, 401. */
    private void rechazarOIgnorar(
            final HttpServletRequest request, final HttpServletResponse response, final FilterChain filterChain)
            throws IOException, ServletException {
        boolean publica;
        try {
            publica = DynamicEndpointAuthorizationManager.pathSinContexto(request).startsWith(PREFIJO_TOKEN_IGNORADO)
                    && autorizacion.esRutaPublica(request);
        } catch (RuntimeException ex) {
            publica = false;
        }
        if (publica) {
            SecurityContextHolder.clearContext();
            filterChain.doFilter(request, response);
            return;
        }
        RespuestaSeguridad.noAutenticado(response);
    }
}
