package co.edu.udea.casilda.model.entity;

import com.fasterxml.jackson.databind.JsonNode;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "rutaexternaalma")
@Getter
@Setter
@NoArgsConstructor
public class RutaExternaAlma extends Auditable {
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
    private Integer version;

    @Column(nullable = false, length = 80)
    private String entidad;

    @Column(length = 500)
    private String motivo;

    @Column(name = "fechaactivacion", nullable = false)
    private LocalDate fechaActivacion;

    @Column(nullable = false, length = 30)
    private String estado;

    @Column(length = 80)
    private String resultado;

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

    @OneToMany(mappedBy = "ruta", fetch = FetchType.LAZY)
    @OrderBy("fechaHora ASC, id ASC")
    private List<SeguimientoRemisionAlma> seguimientos = new ArrayList<>();
}
