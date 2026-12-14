package co.edu.udea.casilda.dto.response;

import co.edu.udea.casilda.model.entity.DerivacionInternaAlma;
import com.fasterxml.jackson.databind.JsonNode;
import java.time.Instant;
import java.util.List;

public record DerivacionInternaAlmaResponse(String idDerivacion, String tipoContexto, String idContexto,
        String destino, String motivo, String estado, Integer version, Instant fechaEnvio, Instant fechaRegistro,
        boolean peligroInminente, JsonNode consentimiento, String resultado, Instant fechaCierre, Long cerradoPor,
        List<SeguimientoRemisionAlmaResponse> seguimientos, String autor, String perfilOrigen,
        Integer numeroControl) {
    public static DerivacionInternaAlmaResponse desde(DerivacionInternaAlma derivacion) {
        boolean atencion = derivacion.getAtencion() != null;
        String codigo = atencion ? derivacion.getAtencion().getCodigo()
                : derivacion.getIdCasoPsicologia() != null ? derivacion.getCodigoCasoPsicologia()
                : derivacion.getCaso().getCodigo();
        return new DerivacionInternaAlmaResponse("DER-%04d".formatted(derivacion.getId()),
                atencion ? "ATENCION_APH" : "CASO", codigo, derivacion.getDestino(), derivacion.getMotivo(),
                derivacion.getEstado(), derivacion.getVersion(), null, derivacion.getFechaRegistro(),
                derivacion.isPeligroInminente(), derivacion.getConsentimiento(), derivacion.getResultado(),
                derivacion.getFechaCierre(),
                derivacion.getCerradoPor() == null ? null : derivacion.getCerradoPor().getId(),
                SeguimientoRemisionAlmaResponse.desde(derivacion.getSeguimientos()),
                derivacion.getAutor() == null ? null : derivacion.getAutor().getNombre(),
                // Una remisión sin origen registrado cuenta como de APH.
                derivacion.getPerfilOrigen() == null ? "APH" : derivacion.getPerfilOrigen(),
                derivacion.getNumeroControl());
    }
}
