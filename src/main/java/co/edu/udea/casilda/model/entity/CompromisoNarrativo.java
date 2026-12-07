package co.edu.udea.casilda.model.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;
import org.hibernate.annotations.Check;
import java.time.LocalDateTime;
import java.util.UUID;

@Entity
@Table(name = "compromiso_narrativo_atencion")
@Check(constraints = "responsable IN ('PERSONA', 'PROFESIONAL') AND "
        + "((responsable = 'PERSONA' AND idgrupoprofesional IS NULL) OR "
        + "(responsable = 'PROFESIONAL' AND idgrupoprofesional IS NOT NULL))")
@Data
public class CompromisoNarrativo extends Auditable {
    @Id
    private UUID id;
    @Column(name = "idatencion", nullable = false)
    private Long idAtencion;
    @Column(nullable = false, length = 20)
    private String responsable;
    @Column(nullable = false, columnDefinition = "text")
    private String descripcion;
    @Column(name = "fechacompromiso", nullable = false)
    private LocalDateTime fechaCompromiso;
    @Column(name = "idgrupoprofesional")
    private Integer idGrupoProfesional;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "idatencion", insertable = false, updatable = false)
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private Atencion atencion;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "idgrupoprofesional", insertable = false, updatable = false)
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private GrupoProfesional grupoProfesional;
}
