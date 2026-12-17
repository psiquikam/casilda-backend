package co.edu.udea.casilda.repository;

import co.edu.udea.casilda.model.entity.DerivacionInternaAlma;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface DerivacionInternaAlmaRepository extends JpaRepository<DerivacionInternaAlma, Long> {
    /** Lista las derivaciones de una atención en orden de registro. */
    List<DerivacionInternaAlma> findByAtencionIdOrderByIdAsc(Long atencionId);

    /** Lista las derivaciones de un caso propio. */
    List<DerivacionInternaAlma> findByAtencionIdInOrderByIdAsc(java.util.Collection<Long> atenciones);

    List<DerivacionInternaAlma> findByIdCasoPsicologiaOrderByIdAsc(Long casoId);

    /** Lista las derivaciones de un caso legado. */
    List<DerivacionInternaAlma> findByCasoIdOrderByIdAsc(Long casoId);

    /** Bloquea la derivación para actualizarla. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<DerivacionInternaAlma> findWithLockById(Long id);

    List<DerivacionInternaAlma> findTop200ByDestinoOrderByFechaRegistroDesc(String destino);
}
