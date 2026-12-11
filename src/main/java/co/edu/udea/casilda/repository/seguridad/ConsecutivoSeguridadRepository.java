package co.edu.udea.casilda.repository.seguridad;

import co.edu.udea.casilda.model.entity.seguridad.ConsecutivoSeguridad;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;

/**
 * Repositorio de los contadores de consecutivos SPyB.
 */
@Repository
public interface ConsecutivoSeguridadRepository extends JpaRepository<ConsecutivoSeguridad, String> {

    /**
     * Lee el contador con bloqueo pesimista (SELECT ... FOR UPDATE) para no repetir números.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT c FROM ConsecutivoSeguridad c WHERE c.clave = :clave")
    Optional<ConsecutivoSeguridad> findForUpdate(@Param("clave") String clave);
}
