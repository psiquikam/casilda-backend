package co.edu.udea.casilda.repository.seguridad;

import co.edu.udea.casilda.model.entity.seguridad.RegistroSeguridad;
import co.edu.udea.casilda.model.entity.seguridad.RemisionSeguridad;
import co.edu.udea.casilda.model.enums.seguridad.DestinoRemisionSeguridad;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import jakarta.persistence.LockModeType;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface RemisionSeguridadRepository extends JpaRepository<RemisionSeguridad, Long> {

    List<RemisionSeguridad> findTop200ByOrderByFechaRemisionDesc();

    /** Las de los registros que hizo un usuario: es lo único que ve la Central. */
    List<RemisionSeguridad> findTop200ByRegistroCreatedByOrderByFechaRemisionDesc(String createdBy);

    List<RemisionSeguridad> findTop200ByDestinoInOrderByFechaRemisionDesc(Collection<DestinoRemisionSeguridad> destinos);

    /**
     * Bloquea la actuación hasta el final de la transacción: dos remisiones simultáneas de la misma actuación
     * se atienden una tras otra, y la segunda ya ve la primera.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from RegistroSeguridad r where r.id = :id")
    Optional<RegistroSeguridad> bloquearActuacion(@Param("id") Long id);

    boolean existsByRegistroIdAndDestino(Long registroId, DestinoRemisionSeguridad destino);
}
