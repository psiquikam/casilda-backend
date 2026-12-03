package co.edu.udea.casilda.repository;

import co.edu.udea.casilda.model.entity.ApreciacionAdicionalAtencion;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface ApreciacionAdicionalAtencionRepository extends JpaRepository<ApreciacionAdicionalAtencion, Long> {
    List<ApreciacionAdicionalAtencion> findByIdAtencionOrderByIdAsc(Long idAtencion);
    void deleteByIdAtencion(Long idAtencion);
}
