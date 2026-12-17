package co.edu.udea.casilda.model.entity.seguridad;

import co.edu.udea.casilda.model.entity.Auditable;
import co.edu.udea.casilda.model.enums.seguridad.TipoRequerimientoUad;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

@Entity
@Table(name = "requerimientouadseguridad")
@Getter
@Setter
@NoArgsConstructor
public class RequerimientoUadSeguridad extends Auditable {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "idremision", nullable = false, updatable = false)
    private RemisionSeguridad remision;

    @Enumerated(EnumType.STRING)
    @Column(name = "tiporequerimiento", nullable = false, updatable = false, length = 40)
    private TipoRequerimientoUad tipoRequerimiento;

    @Column(name = "personarequerida", nullable = false, length = 255)
    private String personaRequerida;

    @Column(name = "cedulapersonarequerida", nullable = false, length = 50)
    private String cedulaPersonaRequerida;

    @Column(name = "fechaaudiencia")
    private Instant fechaAudiencia;

    @Column(name = "estadonotificacion", nullable = false, length = 20)
    private String estadoNotificacion = "PENDIENTE";

    @Column(name = "observaciones", length = 2000)
    private String observaciones;

    @Column(name = "fecharegistro", nullable = false, updatable = false)
    private Instant fechaRegistro;

    @Column(name = "usuarioregistro", nullable = false, updatable = false, length = 255)
    private String usuarioRegistro;
}
