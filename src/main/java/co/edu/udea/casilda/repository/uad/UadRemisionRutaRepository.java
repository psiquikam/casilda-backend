package co.edu.udea.casilda.repository.uad;

import co.edu.udea.casilda.model.entity.uad.UadRemisionRuta;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface UadRemisionRutaRepository extends JpaRepository<UadRemisionRuta, UUID> {

    List<UadRemisionRuta> findByCasoUadIdOrderByFechaAsc(UUID casoUadId);
}
