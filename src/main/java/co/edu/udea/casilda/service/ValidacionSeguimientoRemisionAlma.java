package co.edu.udea.casilda.service;

import co.edu.udea.casilda.model.entity.SeguimientoRemisionAlma;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;
import java.util.Map;
import java.util.Set;

@Component
@RequiredArgsConstructor
public class ValidacionSeguimientoRemisionAlma {
    private final AtencionAlmaService atencionService;

    SeguimientoRemisionAlma crear(JsonNode request, Authentication auth, Instant ahora) {
        ObjectNode datos = atencionService.comprobarObjeto(request, "", Set.of("novedad", "fechaHora", "observaciones"));
        atencionService.validarTipo(datos, "novedad", JsonNode::isTextual, "");
        atencionService.validarTipo(datos, "fechaHora", JsonNode::isTextual, "");
        atencionService.validarTipo(datos, "observaciones", JsonNode::isTextual, "");
        String novedad = datos.path("novedad").asText(null);
        if (novedad == null || novedad.trim().length() < 5 || novedad.length() > 500) {
            throw atencionService.validacion(Map.of("novedad", "Ingrese una novedad de 5 a 500 caracteres."));
        }
        String observaciones = datos.path("observaciones").asText(null);
        if (observaciones != null && observaciones.length() > 500) {
            throw atencionService.validacion(Map.of("observaciones", "Ingrese máximo 500 caracteres."));
        }
        Instant fecha;
        try {
            fecha = OffsetDateTime.parse(datos.path("fechaHora").asText("")).toInstant();
        } catch (DateTimeParseException ex) {
            throw atencionService.validacion(Map.of("fechaHora", "Ingrese una fecha válida con zona horaria."));
        }
        if (fecha.isAfter(ahora.plusSeconds(60))) {
            throw atencionService.validacion(Map.of("fechaHora", "La fecha no puede estar en el futuro."));
        }
        SeguimientoRemisionAlma seguimiento = new SeguimientoRemisionAlma();
        seguimiento.setFechaHora(fecha);
        seguimiento.setNovedad(novedad.trim());
        seguimiento.setObservaciones(observaciones == null || observaciones.isBlank() ? null : observaciones.trim());
        seguimiento.setAutor(atencionService.usuario(auth));
        return seguimiento;
    }
}
