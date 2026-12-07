package co.edu.udea.casilda.repository;

import co.edu.udea.casilda.model.entity.EvidenciaAtencionAlma;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface EvidenciaAtencionAlmaRepository extends JpaRepository<EvidenciaAtencionAlma, Long> {
    /** Busca la evidencia única de una atención. */
    Optional<EvidenciaAtencionAlma> findByAtencionId(Long atencionId);
}
