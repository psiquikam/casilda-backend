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

    /** Lista las derivaciones de un caso propio. */
    List<DerivacionInternaAlma> findByIdCasoPsicologiaOrderByIdAsc(Long casoId);

    /** Lista las derivaciones de un caso legado. */
    List<DerivacionInternaAlma> findByCasoIdOrderByIdAsc(Long casoId);

    /** Obtiene el contexto antes de bloquear la derivación. */
    @Query("""
            select case when a.id is null then 'CASO' else 'ATENCION_APH' end as tipo,
                   coalesce(a.codigo, d.codigoCasoPsicologia, c.codigo) as codigo
            from DerivacionInternaAlma d left join d.atencion a
            left join d.caso c where d.id = :id
            """)
    Optional<ContextoRemisionReferencia> findContextoById(@Param("id") Long id);

    /** Bloquea la derivación para actualizarla. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select d from DerivacionInternaAlma d where d.id = :id")
    Optional<DerivacionInternaAlma> findByIdForUpdate(@Param("id") Long id);
}
