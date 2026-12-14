package co.edu.udea.casilda.config;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.stereotype.Component;

/**
 * Cuerpo JSON de los rechazos de seguridad: 401 NO_AUTENTICADO (sin token o token inválido) y
 * 403 SIN_PERMISO (sesión válida sin permiso). Antes ambos salían sin cuerpo.
 */
@Component
public class RespuestaSeguridad implements AuthenticationEntryPoint, AccessDeniedHandler {
    static final String NO_AUTENTICADO =
            "{\"codigo\":\"NO_AUTENTICADO\",\"mensaje\":\"Inicie sesión para continuar.\",\"detalles\":{}}";
    static final String SIN_PERMISO =
            "{\"codigo\":\"SIN_PERMISO\",\"mensaje\":\"No tiene permiso para realizar esta acción.\",\"detalles\":{}}";

    @Override
    public void commence(HttpServletRequest request, HttpServletResponse response,
                         AuthenticationException authException) throws IOException {
        noAutenticado(response);
    }

    @Override
    public void handle(HttpServletRequest request, HttpServletResponse response,
                       AccessDeniedException accessDeniedException) throws IOException {
        escribir(response, HttpServletResponse.SC_FORBIDDEN, SIN_PERMISO);
    }

    static void noAutenticado(HttpServletResponse response) throws IOException {
        response.setHeader("WWW-Authenticate", "Bearer");
        escribir(response, HttpServletResponse.SC_UNAUTHORIZED, NO_AUTENTICADO);
    }

    private static void escribir(HttpServletResponse response, int status, String cuerpo) throws IOException {
        if (response.isCommitted()) {
            return;
        }
        response.setStatus(status);
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.getWriter().write(cuerpo);
    }
}
