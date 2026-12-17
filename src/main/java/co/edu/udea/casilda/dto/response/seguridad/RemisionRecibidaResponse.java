package co.edu.udea.casilda.dto.response.seguridad;

import co.edu.udea.casilda.model.enums.seguridad.DestinoRemisionSeguridad;

import java.time.Instant;

/** Lo mínimo para que el área destino contacte a la persona; no expone la actuación de Seguridad. */
public record RemisionRecibidaResponse(Long id, String consecutivoSeguridad, Instant fechaRemision,
        DestinoRemisionSeguridad destino, String persona, String documento, String telefono, String motivo,
        String codigoCaso) {
}
