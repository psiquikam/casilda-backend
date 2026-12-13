package co.edu.udea.casilda.repository.seguridad;

import co.edu.udea.casilda.model.entity.seguridad.EventoSeguridad;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

/**
 * Repositorio del historial append-only de SPyB.
 */
@Repository
public interface EventoSeguridadRepository extends JpaRepository<EventoSeguridad, Long> {

    /**
     * Historial de un registro en orden cronológico.
     */
    List<EventoSeguridad> findByRegistroIdOrderByFechaAscIdAsc(Long registroId);
}
