package co.edu.udea.casilda.repository;

import co.edu.udea.casilda.model.entity.AtencionAlmaAph;
import co.edu.udea.casilda.model.entity.Caso;
import co.edu.udea.casilda.model.entity.DerivacionInternaAlma;
import co.edu.udea.casilda.model.entity.RutaExternaAlma;
import jakarta.persistence.EntityManager;
import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.JoinType;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
@RequiredArgsConstructor
public class ConsultaContextoRemisionRepository {
    private final EntityManager entityManager;

    /** Obtiene el contexto antes de bloquear la derivación. */
    public Optional<ContextoRemisionReferencia> buscarDerivacion(Long id) {
        return buscar(DerivacionInternaAlma.class, id);
    }

    /** Obtiene el contexto antes de bloquear la ruta externa. */
    public Optional<ContextoRemisionReferencia> buscarRuta(Long id) {
        return buscar(RutaExternaAlma.class, id);
    }

    private <T> Optional<ContextoRemisionReferencia> buscar(Class<T> entidad, Long id) {
        var builder = entityManager.getCriteriaBuilder();
        var consulta = builder.createTupleQuery();
        var remision = consulta.from(entidad);
        Join<T, AtencionAlmaAph> atencion = remision.join("atencion", JoinType.LEFT);
        Join<T, Caso> caso = remision.join("caso", JoinType.LEFT);
        var tipo = builder.<String>selectCase()
                .when(builder.isNull(atencion.get("id")), "CASO")
                .otherwise("ATENCION_APH");
        var codigo = builder.<String>coalesce()
                .value(atencion.get("codigo"))
                .value(remision.get("codigoCasoPsicologia"))
                .value(caso.get("codigo"));
        consulta.multiselect(tipo.alias("tipo"), codigo.alias("codigo"));
        consulta.where(builder.equal(remision.get("id"), id));
        return entityManager.createQuery(consulta).setMaxResults(1).getResultList().stream().findFirst()
                .map(fila -> new ContextoRemisionReferencia(
                        fila.get("tipo", String.class), fila.get("codigo", String.class)));
    }
}
