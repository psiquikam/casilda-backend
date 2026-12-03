package co.edu.udea.casilda.model.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Data;

@Entity
@Table(name = "apreciacion_adicional_atencion")
@Data
public class ApreciacionAdicionalAtencion {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "idatencion", nullable = false)
    private Long idAtencion;

    @Column(name = "idtipoapreciacion", nullable = false)
    private Integer idTipoApreciacion;

    @Column(nullable = false, columnDefinition = "text")
    private String descripcion;
}
