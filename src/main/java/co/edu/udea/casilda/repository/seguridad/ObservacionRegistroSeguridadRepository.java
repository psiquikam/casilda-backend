package co.edu.udea.casilda.repository.seguridad;

import co.edu.udea.casilda.model.entity.seguridad.ObservacionRegistroSeguridad;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

/**
 * Repositorio de las observaciones acumulativas de los registros de seguridad.
 */
@Repository
public interface ObservacionRegistroSeguridadRepository extends JpaRepository<ObservacionRegistroSeguridad, Long> {
}
