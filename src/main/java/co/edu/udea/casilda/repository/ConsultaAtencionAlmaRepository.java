package co.edu.udea.casilda.repository;

import co.edu.udea.casilda.model.entity.AtencionAlmaAph;
import jakarta.persistence.EntityManager;
import jakarta.persistence.Tuple;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Root;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
@RequiredArgsConstructor
public class ConsultaAtencionAlmaRepository {
    private final EntityManager entityManager;

    public record DatosPersona(String primerNombre, String segundoNombre,
                               String primerApellido, String segundoApellido) {
    }

    /** Busca los datos mínimos de la atención más reciente para el documento. */
    public Optional<DatosPersona> buscarPersonaMasReciente(String tipo, String numero) {
        CriteriaBuilder builder = entityManager.getCriteriaBuilder();
        var consulta = builder.createTupleQuery();
        Root<AtencionAlmaAph> atencion = consulta.from(AtencionAlmaAph.class);
        var tipoParametro = builder.parameter(String.class, "tipo");
        var numeroParametro = builder.parameter(String.class, "numero");
        consulta.multiselect(
                campoPersona(builder, atencion, "primerNombre").alias("primerNombre"),
                campoPersona(builder, atencion, "segundoNombre").alias("segundoNombre"),
                campoPersona(builder, atencion, "primerApellido").alias("primerApellido"),
                campoPersona(builder, atencion, "segundoApellido").alias("segundoApellido"));
        consulta.where(
                builder.equal(campoPersona(builder, atencion, "tipoIdentificacion"), tipoParametro),
                builder.equal(builder.upper(campoPersona(builder, atencion, "numeroIdentificacion")),
                        builder.upper(numeroParametro)));
        consulta.orderBy(builder.desc(atencion.get("fechaCreacion")), builder.desc(atencion.get("id")));
        return entityManager.createQuery(consulta).setParameter("tipo", tipo).setParameter("numero", numero)
                .setMaxResults(1).getResultList().stream()
                .findFirst().map(this::datosPersona);
    }

    private Expression<String> campoPersona(CriteriaBuilder builder, Root<AtencionAlmaAph> atencion, String campo) {
        return builder.function("jsonb_extract_path_text", String.class, atencion.get("datos"),
                builder.literal("persona"), builder.literal(campo));
    }

    private DatosPersona datosPersona(Tuple fila) {
        return new DatosPersona(fila.get("primerNombre", String.class), fila.get("segundoNombre", String.class),
                fila.get("primerApellido", String.class), fila.get("segundoApellido", String.class));
    }
}
