package co.edu.udea.casilda.model.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.Check;
import org.hibernate.annotations.Immutable;

import java.time.Instant;

@Entity
@Table(name = "casopsicologia")
@Check(constraints = "version > 0 AND estado IN ('ABIERTO', 'ACTIVO', 'EN_CIERRE', 'CERRADO')"
        + " AND prioridad IN ('ALTA', 'MEDIA', 'BAJA')"
        + " AND (triajeaph IS NULL OR triajeaph IN ('ALTO', 'MEDIO', 'BAJO'))")
@Immutable
@Getter
@NoArgsConstructor
public class CasoPsicologia {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 16)
    private String codigo;

    @Column(nullable = false)
    private Integer version;

    @Column(nullable = false, length = 20)
    private String estado;

    @Column(nullable = false, length = 10)
    private String prioridad;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "idtipoidentificacion", nullable = false)
    private TipoIdentificacion tipoIdentificacion;

    @Column(name = "numerodocumento", nullable = false, length = 50)
    private String numeroDocumento;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "idpersona")
    private Persona persona;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "idprofesional", nullable = false)
    private Usuario profesional;

    @Column(name = "triajeaph", length = 10)
    private String triajeAph;

    @Column(name = "fechaapertura", nullable = false)
    private Instant fechaApertura;

    @Column(name = "fechaactualizacion", nullable = false)
    private Instant fechaActualizacion;

    @Column(name = "proximocontrol")
    private Instant proximoControl;
}
