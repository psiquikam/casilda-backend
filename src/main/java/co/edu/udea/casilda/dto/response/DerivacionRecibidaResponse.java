package co.edu.udea.casilda.dto.response;

import co.edu.udea.casilda.model.entity.DerivacionInternaAlma;
import com.fasterxml.jackson.databind.JsonNode;
import java.time.Instant;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** Lo mínimo para que Equipo de Atención contacte a la persona; no expone la atención ni el caso clínico. */
public record DerivacionRecibidaResponse(String idDerivacion, String estado, Instant fechaRegistro, String origen,
        String codigoOrigen, String persona, String documento, String telefono, String motivo,
        boolean peligroInminente) {

    public static DerivacionRecibidaResponse desde(DerivacionInternaAlma d) {
        var atencion = d.getAtencion();
        JsonNode datos = atencion == null || atencion.getDatos() == null ? null : atencion.getDatos().path("persona");
        return new DerivacionRecibidaResponse(
                DerivacionInternaAlmaResponse.desde(d).idDerivacion(), d.getEstado(), d.getFechaRegistro(),
                d.getPerfilOrigen(),
                atencion != null ? atencion.getCodigo() : d.getCodigoCasoPsicologia(),
                datos == null ? null : unir(datos, "primerNombre", "segundoNombre", "primerApellido", "segundoApellido"),
                datos == null ? null : texto(datos, "numeroIdentificacion"),
                datos == null ? null : texto(datos, "telefonoPrincipal"),
                d.getMotivo(), d.isPeligroInminente());
    }

    private static String texto(JsonNode persona, String campo) {
        String valor = persona.path(campo).asText("").trim();
        return valor.isEmpty() ? null : valor;
    }

    private static String unir(JsonNode persona, String... campos) {
        String nombre = Stream.of(campos).map(c -> texto(persona, c)).filter(java.util.Objects::nonNull)
                .collect(Collectors.joining(" "));
        return nombre.isEmpty() ? null : nombre;
    }
}
