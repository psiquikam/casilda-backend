package co.edu.udea.casilda.model.entity;

import co.edu.udea.casilda.model.enums.RelacionReportante;
import co.edu.udea.casilda.model.enums.VinculoRolReportante;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.ToString;
import java.time.LocalDateTime;
import java.util.EnumSet;
import java.util.Set;

/**
 * Entidad Remision - Remisión de personas a servicios o dependencias.
 */
@Entity
@Table(name = "remision")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class Remision extends Auditable {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "idremitente", nullable = false)
    private Persona remitente;

    /** Opcional desde el 4/12/2026: lo reemplaza {@link #vinculoRolInstitucional}. Se exige uno de los dos. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "idcargo")
    private Cargo cargo;

    @Enumerated(EnumType.STRING)
    @Column(name = "vinculo_rol_institucional", length = 30)
    private VinculoRolReportante vinculoRolInstitucional;

    @Column(name = "vinculo_rol_institucional_otro", length = 150)
    private String vinculoRolInstitucionalOtro;

    /** Contacto de quien reporta. Dato personal: no registrar en logs. */
    @Column(name = "correo_remitente", length = 150)
    private String correoRemitente;

    @Column(name = "telefono_remitente", length = 12)
    private String telefonoRemitente;

    @ElementCollection(fetch = FetchType.LAZY)
    @CollectionTable(name = "remisionrelacionsituacion", joinColumns = @JoinColumn(name = "idremision"))
    @Enumerated(EnumType.STRING)
    @Column(name = "relacion", nullable = false, length = 30)
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private Set<RelacionReportante> relacionesConLaSituacion = EnumSet.noneOf(RelacionReportante.class);

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "idunidadadministrativa", nullable = false)
    private UnidadAdministrativa unidadAdministrativa;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "idunidadacademica", nullable = false)
    private UnidadAcademica unidadAcademica;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "idcampus", nullable = false)
    private Campus campus;

    @Column(name = "fechacreacion")
    private LocalDateTime fechaCreacion;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "idusuariocreacion")
    private Usuario usuarioCreacion;

    @Column(name = "fechaactualizacion")
    private LocalDateTime fechaActualizacion;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "idusuarioactualizacion")
    private Usuario usuarioActualizacion;

    @PrePersist
    protected void onCreate() {
        if (fechaCreacion == null) {
            fechaCreacion = LocalDateTime.now();
        }
        if (fechaActualizacion == null) {
            fechaActualizacion = LocalDateTime.now();
        }
    }

    @PreUpdate
    protected void onUpdate() {
        fechaActualizacion = LocalDateTime.now();
    }
}
