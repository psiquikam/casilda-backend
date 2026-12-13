package co.edu.udea.casilda.model.entity.seguridad;

import co.edu.udea.casilda.model.enums.seguridad.RespuestaCamaras;
import co.edu.udea.casilda.model.enums.seguridad.RespuestaSiNoNa;
import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * «Descripción de la actuación» (apartado 5 del reporte). Columnas anulables: la actuación es opcional y
 * Hibernate devuelve {@code null} si todas sus columnas lo están. Los tipos de evidencia van en
 * {@link RegistroSeguridad#getTiposEvidencia()} y los archivos en {@link EvidenciaRegistroSeguridad}.
 */
@Embeddable
@Getter
@Setter
@NoArgsConstructor
public class ActuacionSeguridad {

    @Column(name = "descripcionactuacion", columnDefinition = "text")
    private String descripcion;

    @Enumerated(EnumType.STRING)
    @Column(name = "acompanamientopreventivo", length = 20)
    private RespuestaSiNoNa acompanamientoPreventivo;

    @Enumerated(EnumType.STRING)
    @Column(name = "apoyoadicional", length = 20)
    private RespuestaSiNoNa apoyoAdicional;

    @Enumerated(EnumType.STRING)
    @Column(name = "informocentral", length = 20)
    private RespuestaSiNoNa informoCentral;

    @Column(name = "tieneevidencias")
    private Boolean tieneEvidencias;

    @Enumerated(EnumType.STRING)
    @Column(name = "camaras", length = 30)
    private RespuestaCamaras camaras;
}
