package co.edu.udea.casilda.repository.seguridad;

import co.edu.udea.casilda.model.entity.seguridad.RequerimientoUadSeguridad;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface RequerimientoUadSeguridadRepository extends JpaRepository<RequerimientoUadSeguridad, Long> {

    List<RequerimientoUadSeguridad> findTop200ByOrderByFechaRegistroDesc();

    List<RequerimientoUadSeguridad> findByRemisionIdOrderByFechaRegistroDesc(Long remisionId);
}
