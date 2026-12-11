package co.edu.udea.casilda.repository;

import co.edu.udea.casilda.model.entity.EvidenciaSolicitudAtencion;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/**
 * Repositorio de los archivos adjuntos a solicitudes de acompañamiento.
 */
@Repository
public interface EvidenciaSolicitudAtencionRepository extends JpaRepository<EvidenciaSolicitudAtencion, Long> {

    /**
     * Evidencias de una solicitud en orden de carga.
     */
    List<EvidenciaSolicitudAtencion> findBySolicitudIdOrderByIdAsc(Long solicitudId);

    /**
     * Cantidad de evidencias de una solicitud.
     */
    long countBySolicitudId(Long solicitudId);

    /**
     * Evidencia solo si pertenece a la solicitud indicada.
     */
    Optional<EvidenciaSolicitudAtencion> findByIdAndSolicitudId(Long id, Long solicitudId);
}
