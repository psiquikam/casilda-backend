package co.edu.udea.casilda.dto.response;

import co.edu.udea.casilda.model.entity.DerivacionInternaAlma;
import com.fasterxml.jackson.databind.JsonNode;
import java.time.Instant;
import java.util.List;

public record DerivacionInternaAlmaResponse(String idDerivacion, String tipoContexto, String idContexto,
        String destino, String motivo, String estado, Integer version, Instant fechaEnvio, Instant fechaRegistro,
        boolean peligroInminente, JsonNode consentimiento, String resultado,
        List<SeguimientoRemisionAlmaResponse> seguimientos) {
    public static DerivacionInternaAlmaResponse desde(DerivacionInternaAlma derivacion) {
        return new DerivacionInternaAlmaResponse("DER-%04d".formatted(derivacion.getId()), "ATENCION_APH",
                derivacion.getAtencion().getCodigo(), derivacion.getDestino(), derivacion.getMotivo(),
                derivacion.getEstado(), derivacion.getVersion(), null, derivacion.getFechaRegistro(),
                derivacion.isPeligroInminente(), derivacion.getConsentimiento(), derivacion.getResultado(),
                SeguimientoRemisionAlmaResponse.desde(derivacion.getSeguimientos()));
    }
}
