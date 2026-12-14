package co.edu.udea.casilda.model.entity;

import com.fasterxml.jackson.databind.JsonNode;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "derivacioninternaalma")
@Getter
@Setter
@NoArgsConstructor
public class DerivacionInternaAlma extends Auditable {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "idatencion", updatable = false)
    private AtencionAlmaAph atencion;

    @Column(name = "idcasopsicologia", updatable = false)
    private Long idCasoPsicologia;

    @Column(name = "codigocasopsicologia", length = 16, updatable = false)
    private String codigoCasoPsicologia;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "idcaso", updatable = false)
    private Caso caso;

    @Column(nullable = false)
    private Integer version = 1;

    @Column(nullable = false, length = 30)
    private String estado = "REGISTRADA";

    @Column(length = 500)
    private String resultado;

    @Column(nullable = false, length = 80)
    private String destino;

    /** Quien registró la remisión. Nulo en las anteriores a la fase 3 que el script no pudo resolver. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "idusuarioautor", updatable = false)
    private Usuario autor;

    /** Submódulo desde el que se registró: APH o PSICOLOGIA. */
    @Column(name = "perfilorigen", length = 20, updatable = false)
    private String perfilOrigen;

    /** Control en el que se registró; 1 es el primer contacto. */
    @Column(name = "numerocontrol", updatable = false)
    private Integer numeroControl;

    @Column(length = 500)
    private String motivo;

    @Column(name = "peligroinminente", nullable = false)
    private boolean peligroInminente;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(columnDefinition = "jsonb")
    private JsonNode consentimiento;

    @Column(name = "fecharegistro", nullable = false, updatable = false)
    private Instant fechaRegistro;

    @Column(name = "fechacierre")
    private Instant fechaCierre;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "idusuariocierre")
    private Usuario cerradoPor;

    @OneToMany(mappedBy = "derivacion", fetch = FetchType.LAZY)
    @OrderBy("fechaHora ASC, id ASC")
    private List<SeguimientoRemisionAlma> seguimientos = new ArrayList<>();
}
