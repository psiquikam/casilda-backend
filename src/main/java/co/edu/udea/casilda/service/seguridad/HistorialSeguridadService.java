package co.edu.udea.casilda.service.seguridad;

import co.edu.udea.casilda.model.entity.seguridad.EventoSeguridad;
import co.edu.udea.casilda.model.entity.seguridad.RegistroSeguridad;
import co.edu.udea.casilda.model.enums.seguridad.AccionEventoSeguridad;
import co.edu.udea.casilda.model.enums.seguridad.EstadoRegistroSeguridad;
import co.edu.udea.casilda.repository.seguridad.EventoSeguridadRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Map;

/**
 * Agrega eventos al historial append-only. Corre dentro de la transacción del cambio: si el cambio falla, el
 * evento tampoco queda.
 */
@Service
@RequiredArgsConstructor
public class HistorialSeguridadService {

    private final EventoSeguridadRepository eventos;

    @Transactional(propagation = Propagation.MANDATORY)
    public void registrar(final RegistroSeguridad registro, final SeguridadUsuarioActual.Actor actor,
                          final AccionEventoSeguridad accion, final EstadoRegistroSeguridad estadoAnterior,
                          final String detalle, final Map<String, Object> cambios) {
        final EventoSeguridad evento = new EventoSeguridad();
        evento.setRegistro(registro);
        evento.setReferencia(registro.getConsecutivo());
        evento.setAccion(accion);
        evento.setFecha(Instant.now());
        evento.setActor(actor.nombre());
        evento.setEstadoAnterior(estadoAnterior == null ? null : estadoAnterior.name());
        evento.setEstadoNuevo(registro.getEstado().name());
        evento.setDetalle(detalle);
        evento.setCambios(cambios == null || cambios.isEmpty() ? null : cambios);
        eventos.save(evento);
    }

    /** Evento sobre algo que no es un registro (una solicitud, una consulta de persona...). */
    @Transactional(propagation = Propagation.MANDATORY)
    public void registrar(final String referencia, final String actor, final AccionEventoSeguridad accion,
                          final String detalle, final Map<String, Object> cambios) {
        final EventoSeguridad evento = new EventoSeguridad();
        evento.setReferencia(referencia);
        evento.setAccion(accion);
        evento.setFecha(Instant.now());
        evento.setActor(actor);
        evento.setDetalle(detalle);
        evento.setCambios(cambios == null || cambios.isEmpty() ? null : cambios);
        eventos.save(evento);
    }
}
