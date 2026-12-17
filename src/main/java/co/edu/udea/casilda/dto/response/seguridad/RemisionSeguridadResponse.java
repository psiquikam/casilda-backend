package co.edu.udea.casilda.dto.response.seguridad;

import co.edu.udea.casilda.model.entity.seguridad.RemisionSeguridad;
import co.edu.udea.casilda.model.enums.seguridad.DestinoRemisionSeguridad;

import java.time.Instant;

public record RemisionSeguridadResponse(Long id, Long idRegistroSeguridad, String consecutivoSeguridad, Long idCaso,
        String codigoCaso, DestinoRemisionSeguridad destino, String destinoNombre, String motivo, Instant fechaRemision,
        String usuarioRemitente, String estadoRemision, String consecutivoRecibidoUad, String radicadoDisciplinarioUad,
        String estadoProcesoUad, String entidadExterna, String medioNotificacion) {

    public static RemisionSeguridadResponse desde(final RemisionSeguridad r) {
        final var registro = r.getRegistro();
        final var caso = registro.getCaso();
        return new RemisionSeguridadResponse(r.getId(), registro.getId(), registro.getConsecutivo(),
                caso == null ? null : caso.getId(), caso == null ? null : caso.getCodigo(), r.getDestino(),
                r.getDestino().getNombre(), r.getMotivo(), r.getFechaRemision(), r.getUsuarioRemitente(),
                r.getEstadoRemision(), r.getConsecutivoRecibidoUad(), r.getRadicadoDisciplinarioUad(),
                r.getEstadoProcesoUad(), r.getEntidadExterna(), r.getMedioNotificacion());
    }
}
