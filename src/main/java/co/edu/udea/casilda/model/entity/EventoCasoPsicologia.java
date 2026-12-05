package co.edu.udea.casilda.model.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

@Entity
@Table(name = "eventocasopsicologia")
@Getter
@Setter
@NoArgsConstructor
public class EventoCasoPsicologia extends Auditable {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "idcasopsicologia", nullable = false)
    private CasoPsicologia caso;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "idusuario", nullable = false)
    private Usuario usuario;

    @Column(nullable = false, length = 30)
    private String accion;

    @Column(nullable = false, length = 500)
    private String detalle;

    @Column(nullable = false)
    private Instant fecha;
}
