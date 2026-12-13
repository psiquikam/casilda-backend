package co.edu.udea.casilda.repository.seguridad;

import co.edu.udea.casilda.model.entity.seguridad.SolicitudSeguridad;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

/**
 * Repositorio de los datos SPyB de las solicitudes de acompañamiento.
 */
@Repository
public interface SolicitudSeguridadRepository extends JpaRepository<SolicitudSeguridad, Long> {

    /**
     * Datos SPyB de una solicitud, si se radicó desde SPyB.
     */
    Optional<SolicitudSeguridad> findBySolicitudId(Long solicitudId);

    /**
     * Página de solicitudes radicadas desde SPyB con la solicitud, su tipo, medio y solicitante.
     */
    @EntityGraph(attributePaths = {"solicitud", "solicitud.tipoSolicitud", "solicitud.medioSolicitud", "solicitud.solicitante"})
    Page<SolicitudSeguridad> findAllBy(Pageable pageable);

    /**
     * Página filtrada por si ya tienen responsable asignado.
     */
    @EntityGraph(attributePaths = {"solicitud", "solicitud.tipoSolicitud", "solicitud.medioSolicitud", "solicitud.solicitante"})
    Page<SolicitudSeguridad> findByFechaAsignacionIsNull(Pageable pageable);

    /**
     * Página de solicitudes que ya tienen responsable.
     */
    @EntityGraph(attributePaths = {"solicitud", "solicitud.tipoSolicitud", "solicitud.medioSolicitud", "solicitud.solicitante"})
    Page<SolicitudSeguridad> findByFechaAsignacionIsNotNull(Pageable pageable);
}
