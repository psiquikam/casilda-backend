package co.edu.udea.casilda.repository;

import co.edu.udea.casilda.model.entity.CasoPsicologia;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface CasoPsicologiaRepository extends JpaRepository<CasoPsicologia, Long> {
    /** Busca un caso por su identificador público. */
    Optional<CasoPsicologia> findByCodigo(String codigo);

    /** Bloquea un caso mientras se gestionan sus remisiones. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<CasoPsicologia> findWithLockByCodigo(String codigo);
}
