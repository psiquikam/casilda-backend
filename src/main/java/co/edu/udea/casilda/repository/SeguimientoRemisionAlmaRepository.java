package co.edu.udea.casilda.repository;

import co.edu.udea.casilda.model.entity.SeguimientoRemisionAlma;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface SeguimientoRemisionAlmaRepository extends JpaRepository<SeguimientoRemisionAlma, Long> {
}
