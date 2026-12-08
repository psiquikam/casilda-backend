package co.edu.udea.casilda.model.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;

@Entity
@Table(name = "apreciacion_adicional_atencion")
@Data
public class ApreciacionAdicionalAtencion extends Auditable {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "idatencion", nullable = false)
    private Long idAtencion;

    @Column(name = "idtipoapreciacion", nullable = false)
    private Integer idTipoApreciacion;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "idatencion", insertable = false, updatable = false)
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private Atencion atencion;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "idtipoapreciacion", insertable = false, updatable = false)
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private TipoApreciacion tipoApreciacion;

    @Column(nullable = false, columnDefinition = "text")
    private String descripcion;
}
