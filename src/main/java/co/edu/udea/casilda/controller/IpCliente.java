package co.edu.udea.casilda.controller;

import jakarta.servlet.http.HttpServletRequest;

/**
 * Dirección IP de quien hace la petición. Detrás del proxy de QA/producción la IP real viaja en
 * {@code X-Forwarded-For} (la primera es la del cliente); sin proxy se usa la del socket.
 */
public final class IpCliente {

    private IpCliente() {
    }

    public static String de(final HttpServletRequest request) {
        final String reenviada = request.getHeader("X-Forwarded-For");
        if (reenviada != null && !reenviada.isBlank()) {
            final String primera = reenviada.split(",")[0].trim();
            if (!primera.isEmpty() && primera.length() <= 45) {
                return primera;
            }
        }
        final String remota = request.getRemoteAddr();
        return remota != null && remota.length() <= 45 ? remota : null;
    }
}
