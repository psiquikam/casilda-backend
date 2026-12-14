package co.edu.udea.casilda.repository;

import co.edu.udea.casilda.model.entity.EvidenciaAtencionAlma;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface EvidenciaAtencionAlmaRepository extends JpaRepository<EvidenciaAtencionAlma, Long> {
    /** Evidencias de una atención en el orden en que se cargaron. */
    List<EvidenciaAtencionAlma> findByAtencionIdOrderByIdAsc(Long atencionId);
}
