package co.edu.udea.casilda.repository.seguridad;

import co.edu.udea.casilda.model.entity.seguridad.EvidenciaRegistroSeguridad;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

/**
 * Repositorio de los archivos adjuntos a registros de seguridad.
 */
@Repository
public interface EvidenciaRegistroSeguridadRepository extends JpaRepository<EvidenciaRegistroSeguridad, Long> {

    /**
     * Evidencia solo si pertenece al registro indicado.
     */
    Optional<EvidenciaRegistroSeguridad> findByIdAndRegistroId(Long id, Long registroId);

    /**
     * Cantidad de evidencias del registro.
     */
    long countByRegistroId(Long registroId);
}
