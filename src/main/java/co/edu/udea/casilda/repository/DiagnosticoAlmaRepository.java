package co.edu.udea.casilda.repository;

import co.edu.udea.casilda.model.entity.DiagnosticoAlma;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface DiagnosticoAlmaRepository extends JpaRepository<DiagnosticoAlma, String> {
    /** Diagnóstico vigente por código. */
    Optional<DiagnosticoAlma> findByCodigoAndActivoTrue(String codigo);

    /** Busca diagnósticos vigentes por código o por nombre, sin distinguir mayúsculas ni tildes. */
    @Query(value = """
            SELECT d.* FROM diagnosticoalma d
            WHERE d.activo
              AND (upper(d.codigo) LIKE upper(:q) || '%'
                   OR translate(lower(d.nombre), 'áéíóúü', 'aeiouu')
                      LIKE '%' || translate(lower(:q), 'áéíóúü', 'aeiouu') || '%')
            ORDER BY CASE WHEN upper(d.codigo) LIKE upper(:q) || '%' THEN 0 ELSE 1 END, d.codigo
            LIMIT :limite
            """, nativeQuery = true)
    List<DiagnosticoAlma> buscar(@Param("q") String q, @Param("limite") int limite);
}
