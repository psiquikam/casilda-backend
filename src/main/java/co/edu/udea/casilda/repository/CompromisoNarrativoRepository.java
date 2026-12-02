package co.edu.udea.casilda.repository;

import co.edu.udea.casilda.model.entity.CompromisoNarrativo;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.UUID;

public interface CompromisoNarrativoRepository extends JpaRepository<CompromisoNarrativo, UUID> {
    List<CompromisoNarrativo> findByIdAtencionOrderByFechaCompromisoAsc(Long idAtencion);
}
