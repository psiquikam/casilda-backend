package co.edu.udea.casilda.repository;

import co.edu.udea.casilda.model.entity.DerivacionInternaAlma;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface DerivacionInternaAlmaRepository extends JpaRepository<DerivacionInternaAlma, Long> {
    /** Lista las derivaciones de una atención en orden de registro. */
    List<DerivacionInternaAlma> findByAtencionIdOrderByIdAsc(Long atencionId);

    /** Obtiene la atención antes de bloquear la derivación. */
    @Query("select d.atencion.codigo from DerivacionInternaAlma d where d.id = :id")
    Optional<String> findCodigoAtencionById(@Param("id") Long id);

    /** Bloquea la derivación para actualizarla. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select d from DerivacionInternaAlma d where d.id = :id")
    Optional<DerivacionInternaAlma> findByIdForUpdate(@Param("id") Long id);
}
