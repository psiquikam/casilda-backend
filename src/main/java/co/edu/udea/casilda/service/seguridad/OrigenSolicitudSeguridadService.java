package co.edu.udea.casilda.service.seguridad;

import co.edu.udea.casilda.model.entity.SolicitudAtencion;
import co.edu.udea.casilda.model.entity.seguridad.SolicitudSeguridad;
import co.edu.udea.casilda.model.enums.seguridad.AccionEventoSeguridad;
import co.edu.udea.casilda.repository.seguridad.SolicitudSeguridadRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

/**
 * Marca como SPyB las solicitudes que radica un usuario con rol {@code SPB_*} (D3) y deja el evento en el
 * historial. Corre dentro de la transacción de la radicación.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class OrigenSolicitudSeguridadService {

    private final SolicitudSeguridadRepository repository;
    private final SeguridadUsuarioActual usuarioActual;
    private final HistorialSeguridadService historial;

    /** {@code true} si la radicación debe aplicar las reglas del formulario de Seguridad. */
    public boolean esSesionSpyb(final boolean desdeSeguridad) {
        return actor(desdeSeguridad).isPresent();
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public Optional<SolicitudSeguridad> registrar(final SolicitudAtencion solicitud, final boolean desdeSeguridad) {
        return actor(desdeSeguridad).map(actor -> {
            final SolicitudSeguridad datos = new SolicitudSeguridad();
            datos.setSolicitud(solicitud);
            datos.setRegistradaPor(actor.perfil());
            datos.setNombreRegistro(actor.nombre());
            final SolicitudSeguridad guardada = repository.save(datos);
            historial.registrar("SOL-" + solicitud.getId(), actor.nombre(), AccionEventoSeguridad.SOLICITUD_RADICADA,
                    "Radicada desde SPyB (" + actor.perfil().name() + ").", null);
            log.info("Solicitud {} radicada desde SPyB", solicitud.getId());
            return guardada;
        });
    }

    private Optional<SeguridadUsuarioActual.Actor> actor(final boolean desdeSeguridad) {
        return usuarioActual.spyb().or(() -> desdeSeguridad ? usuarioActual.admin() : Optional.empty());
    }

    @Transactional(readOnly = true)
    public Optional<SolicitudSeguridad> buscar(final Long idSolicitud) {
        return repository.findBySolicitudId(idSolicitud);
    }
}
