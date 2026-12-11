package co.edu.udea.casilda.repository.seguridad;

import co.edu.udea.casilda.model.entity.seguridad.RegistroSeguridad;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.stereotype.Repository;

import java.util.Optional;

/**
 * Repositorio de las actuaciones de seguridad.
 */
@Repository
public interface RegistroSeguridadRepository
        extends JpaRepository<RegistroSeguridad, Long>, JpaSpecificationExecutor<RegistroSeguridad> {

    /**
     * Registro con su campus cargado, para la ficha.
     */
    @EntityGraph(attributePaths = "campus")
    Optional<RegistroSeguridad> findWithCampusById(Long id);
}
