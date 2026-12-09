package co.edu.udea.casilda.model.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

@Entity
@Table(name = "seguimientoremisionalma")
@Getter
@Setter
@NoArgsConstructor
public class SeguimientoRemisionAlma extends Auditable {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "idderivacion")
    private DerivacionInternaAlma derivacion;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "idruta")
    private RutaExternaAlma ruta;

    @Column(name = "fechahora", nullable = false)
    private Instant fechaHora;

    @Column(nullable = false, length = 500)
    private String novedad;

    @Column(length = 500)
    private String observaciones;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "idusuario", nullable = false)
    private Usuario autor;
}
