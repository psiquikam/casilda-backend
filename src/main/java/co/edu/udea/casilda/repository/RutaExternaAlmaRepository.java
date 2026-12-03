package co.edu.udea.casilda.repository;

import co.edu.udea.casilda.model.entity.RutaExternaAlma;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface RutaExternaAlmaRepository extends JpaRepository<RutaExternaAlma, Long> {
    /** Lista las rutas de una atención en orden de creación. */
    List<RutaExternaAlma> findByAtencionIdOrderByIdAsc(Long atencionId);

    /** Lista las rutas de un caso propio. */
    List<RutaExternaAlma> findByIdCasoPsicologiaOrderByIdAsc(Long casoId);

    /** Lista las rutas de un caso legado. */
    List<RutaExternaAlma> findByCasoIdOrderByIdAsc(Long casoId);

    /** Comprueba si hay rutas pendientes de cierre para la atención. */
    boolean existsByAtencionIdAndEstadoNot(Long atencionId, String estado);

    /** Obtiene el contexto antes de bloquear la ruta. */
    @Query("""
            select case when a.id is null then 'CASO' else 'ATENCION_APH' end as tipo,
                   coalesce(a.codigo, r.codigoCasoPsicologia, c.codigo) as codigo
            from RutaExternaAlma r left join r.atencion a
            left join r.caso c where r.id = :id
            """)
    Optional<ContextoRemisionReferencia> findContextoById(@Param("id") Long id);

    /** Bloquea la ruta durante la comprobación de versión y actualización. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from RutaExternaAlma r where r.id = :id")
    Optional<RutaExternaAlma> findByIdForUpdate(@Param("id") Long id);
}
