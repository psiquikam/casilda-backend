package co.edu.udea.casilda.model.entity;

import jakarta.persistence.*;
import lombok.Data;
import lombok.NoArgsConstructor;
import java.time.LocalDateTime;

@Entity
@Table(name = "remisionatencion")
@Data
@NoArgsConstructor
public class RemisionAtencion extends Auditable {
    /** Identificador propio: una atención admite varias remisiones del mismo tipo. */
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "idatencion", nullable = false)
    private Long idAtencion;

    @Column(name = "idtiporemision", nullable = false)
    private Integer idTipoRemision;

    @Column(name = "cual")
    private String cual;

    @Column(name = "fecha", nullable = false)
    private LocalDateTime fecha;

    public RemisionAtencion(Long idAtencion, Integer idTipoRemision, String cual, LocalDateTime fecha) {
        this.idAtencion = idAtencion;
        this.idTipoRemision = idTipoRemision;
        this.cual = cual;
        this.fecha = fecha;
    }
}
