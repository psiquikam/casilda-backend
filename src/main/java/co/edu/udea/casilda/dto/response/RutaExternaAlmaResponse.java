package co.edu.udea.casilda.dto.response;

import co.edu.udea.casilda.model.entity.RutaExternaAlma;
import com.fasterxml.jackson.databind.JsonNode;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

public record RutaExternaAlmaResponse(String idRuta, Integer version, String tipoContexto,
        String idContexto, String entidad, String motivo, LocalDate fechaActivacion, String estado,
        String resultado, Instant fechaCierre, Long cerradoPor, boolean peligroInminente, JsonNode consentimiento,
        List<SeguimientoRemisionAlmaResponse> seguimientos, String entidadOtra, String autor,
        String perfilOrigen, Integer numeroControl) {
    public static RutaExternaAlmaResponse desde(RutaExternaAlma ruta) {
        boolean atencion = ruta.getAtencion() != null;
        String codigo = atencion ? ruta.getAtencion().getCodigo()
                : ruta.getIdCasoPsicologia() != null ? ruta.getCodigoCasoPsicologia()
                : ruta.getCaso().getCodigo();
        return new RutaExternaAlmaResponse("RUT-%04d".formatted(ruta.getId()), ruta.getVersion(),
                atencion ? "ATENCION_APH" : "CASO", codigo, ruta.getEntidad(), ruta.getMotivo(),
                ruta.getFechaActivacion(), ruta.getEstado(), ruta.getResultado(), ruta.getFechaCierre(),
                ruta.getCerradoPor() == null ? null : ruta.getCerradoPor().getId(),
                ruta.isPeligroInminente(), ruta.getConsentimiento(),
                SeguimientoRemisionAlmaResponse.desde(ruta.getSeguimientos()), ruta.getEntidadOtra(),
                ruta.getAutor() == null ? null : ruta.getAutor().getNombre(),
                // Una remisión sin origen registrado cuenta como de APH.
                ruta.getPerfilOrigen() == null ? "APH" : ruta.getPerfilOrigen(), ruta.getNumeroControl());
    }
}
