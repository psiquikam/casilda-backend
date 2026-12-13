package co.edu.udea.casilda.repository;

import co.edu.udea.casilda.model.entity.EvidenciaSolicitud;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface EvidenciaSolicitudRepository extends JpaRepository<EvidenciaSolicitud, Long> {
    List<EvidenciaSolicitud> findBySolicitudIdOrderByIdAsc(Long solicitudId);
    Optional<EvidenciaSolicitud> findByIdAndSolicitudId(Long id, Long solicitudId);
}
