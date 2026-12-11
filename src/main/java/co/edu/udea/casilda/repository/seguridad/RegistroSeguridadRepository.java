package co.edu.udea.casilda.repository.seguridad;

import co.edu.udea.casilda.model.entity.seguridad.RegistroSeguridad;
import co.edu.udea.casilda.model.enums.seguridad.EstadoRegistroSeguridad;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.stereotype.Repository;

import java.util.Collection;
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

    /**
     * Cantidad de registros en alguno de los estados, para los contadores de la bandeja.
     */
    long countByEstadoIn(Collection<EstadoRegistroSeguridad> estados);
}
