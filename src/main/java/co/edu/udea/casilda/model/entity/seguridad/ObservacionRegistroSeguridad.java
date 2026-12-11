package co.edu.udea.casilda.model.entity.seguridad;

import co.edu.udea.casilda.model.entity.Auditable;
import co.edu.udea.casilda.model.enums.seguridad.PerfilSeguridad;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.Immutable;

import java.time.Instant;

/**
 * Observación del analista o de la Central sobre un registro. Acumulativas: {@code @Immutable} impide editarlas y
 * ningún servicio las borra (contrato SPyB, Parte A §4).
 */
@Entity
@Immutable
@Table(name = "observacionregistroseguridad",
        indexes = @Index(name = "ix_observacionregistroseguridad_registro", columnList = "idregistroseguridad, fecha"))
@Getter
@Setter
@NoArgsConstructor
public class ObservacionRegistroSeguridad extends Auditable {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "idregistroseguridad", nullable = false, updatable = false)
    private RegistroSeguridad registro;

    @Enumerated(EnumType.STRING)
    @Column(name = "origen", nullable = false, length = 20, updatable = false)
    private PerfilSeguridad origen;

    @Column(name = "autor", nullable = false, length = 255, updatable = false)
    private String autor;

    @Column(name = "fecha", nullable = false, updatable = false)
    private Instant fecha;

    @Column(name = "texto", nullable = false, columnDefinition = "text", updatable = false)
    private String texto;
}
