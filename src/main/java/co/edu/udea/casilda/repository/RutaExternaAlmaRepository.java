package co.edu.udea.casilda.repository;

import co.edu.udea.casilda.model.entity.RutaExternaAlma;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface RutaExternaAlmaRepository extends JpaRepository<RutaExternaAlma, Long> {
    /** Lista las rutas de una atención en orden de creación. */
    List<RutaExternaAlma> findByAtencionIdOrderByIdAsc(Long atencionId);

    /** Lista las rutas de varias atenciones (las vinculadas a un caso). */
    List<RutaExternaAlma> findByAtencionIdInOrderByIdAsc(java.util.Collection<Long> atenciones);

    /** Lista las rutas de un caso propio. */
    List<RutaExternaAlma> findByIdCasoPsicologiaOrderByIdAsc(Long casoId);

    /** Lista las rutas de un caso legado. */
    List<RutaExternaAlma> findByCasoIdOrderByIdAsc(Long casoId);

    /** Comprueba si hay rutas pendientes de cierre para la atención. */
    boolean existsByAtencionIdAndEstadoNot(Long atencionId, String estado);

    /** Bloquea la ruta durante la comprobación de versión y actualización. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<RutaExternaAlma> findWithLockById(Long id);
}
