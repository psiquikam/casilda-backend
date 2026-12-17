package co.edu.udea.casilda.dto.response.seguridad;

import co.edu.udea.casilda.model.entity.seguridad.RequerimientoUadSeguridad;
import co.edu.udea.casilda.model.enums.seguridad.TipoRequerimientoUad;

import java.time.Instant;

public record RequerimientoUadResponse(Long id, Long idRemision, TipoRequerimientoUad tipoRequerimiento,
        String tipoRequerimientoNombre, String personaRequerida, String cedulaPersonaRequerida, Instant fechaAudiencia,
        String estadoNotificacion, String observaciones, Instant fechaRegistro, String usuarioRegistro) {

    public static RequerimientoUadResponse desde(final RequerimientoUadSeguridad r) {
        return new RequerimientoUadResponse(r.getId(), r.getRemision().getId(), r.getTipoRequerimiento(),
                r.getTipoRequerimiento().getNombre(), r.getPersonaRequerida(), r.getCedulaPersonaRequerida(),
                r.getFechaAudiencia(), r.getEstadoNotificacion(), r.getObservaciones(), r.getFechaRegistro(),
                r.getUsuarioRegistro());
    }
}
