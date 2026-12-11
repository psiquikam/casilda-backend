package co.edu.udea.casilda.service.seguridad;

import co.edu.udea.casilda.model.entity.seguridad.PersonaRegistroSeguridad;
import co.edu.udea.casilda.model.entity.seguridad.RegistroSeguridad;
import co.edu.udea.casilda.model.enums.seguridad.AccionEventoSeguridad;
import co.edu.udea.casilda.model.enums.seguridad.EstadoRegistroSeguridad;
import co.edu.udea.casilda.model.enums.seguridad.ParticipacionPersonaSeguridad;
import co.edu.udea.casilda.model.enums.seguridad.PerfilSeguridad;
import co.edu.udea.casilda.repository.CasoRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Regla de entrada a la revisión (decisión 7): cuando el analista abre por primera vez un registro NUEVO o le
 * agrega la primera observación, pasa a EN_REVISION; si el documento de la persona atendida coincide con algún
 * caso, pasa a PENDIENTE_VINCULACION. Nunca vincula: solo deja la sugerencia a la vista.
 */
@Component
@RequiredArgsConstructor
public class RevisionRegistroSeguridad {

    private final CasoRepository casoRepository;
    private final HistorialSeguridadService historial;

    /** @return {@code true} si cambió el estado (y dejó el evento en el historial). */
    @Transactional(propagation = Propagation.MANDATORY)
    public boolean iniciarSiAplica(final RegistroSeguridad registro, final SeguridadUsuarioActual.Actor actor) {
        if (actor.perfil() != PerfilSeguridad.ANALISTA || registro.getEstado() != EstadoRegistroSeguridad.NUEVO) {
            return false;
        }
        final String documento = registro.persona(ParticipacionPersonaSeguridad.ATENDIDA)
                .map(PersonaRegistroSeguridad::getNumeroDocumento).orElse(null);
        final boolean conSugerencias = documento != null
                && !casoRepository.findByCitaSolicitudAtencionSolicitanteNumeroDocumento(documento).isEmpty();
        registro.setEstado(conSugerencias ? EstadoRegistroSeguridad.PENDIENTE_VINCULACION : EstadoRegistroSeguridad.EN_REVISION);
        historial.registrar(registro, actor, AccionEventoSeguridad.REVISION_INICIADA, EstadoRegistroSeguridad.NUEVO,
                conSugerencias ? "Hay casos con el documento de la persona atendida." : null, null);
        return true;
    }
}
