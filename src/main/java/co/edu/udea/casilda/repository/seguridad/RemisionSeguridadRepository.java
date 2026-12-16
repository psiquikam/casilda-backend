package co.edu.udea.casilda.repository.seguridad;

import co.edu.udea.casilda.model.entity.seguridad.RemisionSeguridad;
import co.edu.udea.casilda.model.enums.seguridad.DestinoRemisionSeguridad;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;

public interface RemisionSeguridadRepository extends JpaRepository<RemisionSeguridad, Long> {

    List<RemisionSeguridad> findTop200ByOrderByFechaRemisionDesc();

    /** Las de los registros que hizo un usuario: es lo único que ve la Central. */
    List<RemisionSeguridad> findTop200ByRegistroCreatedByOrderByFechaRemisionDesc(String createdBy);

    List<RemisionSeguridad> findTop200ByDestinoInOrderByFechaRemisionDesc(Collection<DestinoRemisionSeguridad> destinos);

    boolean existsByRegistroIdAndDestino(Long registroId, DestinoRemisionSeguridad destino);
}
