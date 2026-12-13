package co.edu.udea.casilda.model.entity.seguridad;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

/**
 * Ventana de consultas de personas por usuario SPyB (D5). La actualiza {@code LimiteConsultaSeguridadService}
 * con SQL atómico; la entidad solo existe para que Hibernate cree la tabla.
 */
@Entity
@Table(name = "limiteconsultaseguridad")
@Getter
@Setter
@NoArgsConstructor
public class LimiteConsultaSeguridad {

    @Id
    @Column(name = "idusuario")
    private Long idUsuario;

    @Column(name = "inicio", nullable = false)
    private Instant inicio;

    @Column(name = "cantidad", nullable = false)
    private int cantidad;
}
