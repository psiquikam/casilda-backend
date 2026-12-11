package co.edu.udea.casilda.model.entity.seguridad;

import co.edu.udea.casilda.model.entity.Auditable;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Contador por prefijo y año de los consecutivos SPyB ({@code SPB-2026}, {@code ORD-2026}...). Se lee con
 * bloqueo pesimista para que dos registros simultáneos nunca reciban el mismo número.
 */
@Entity
@Table(name = "consecutivoseguridad")
@Getter
@Setter
@NoArgsConstructor
public class ConsecutivoSeguridad extends Auditable {

    @Id
    @Column(name = "clave", length = 20)
    private String clave;

    @Column(name = "ultimo", nullable = false)
    private long ultimo;
}
