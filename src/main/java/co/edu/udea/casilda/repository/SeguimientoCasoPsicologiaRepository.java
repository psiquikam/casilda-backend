package co.edu.udea.casilda.repository;

import co.edu.udea.casilda.model.entity.SeguimientoCasoPsicologia;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface SeguimientoCasoPsicologiaRepository extends JpaRepository<SeguimientoCasoPsicologia, Long> {
    /** Seguimientos de un caso en el orden en que se registraron. */
    List<SeguimientoCasoPsicologia> findByCaso_IdOrderByNumeroAsc(Long casoId);

    long countByCaso_Id(Long casoId);
}
