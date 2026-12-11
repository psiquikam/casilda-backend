package co.edu.udea.casilda.model.entity.seguridad;

import co.edu.udea.casilda.model.entity.Auditable;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Referencia privada a un archivo adjunto a un registro; el contenido vive fuera de la raíz pública. */
@Entity
@Table(name = "evidenciaregistroseguridad")
@Getter
@Setter
@NoArgsConstructor
public class EvidenciaRegistroSeguridad extends Auditable {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "idregistroseguridad", nullable = false)
    private RegistroSeguridad registro;

    @Column(name = "nombre_original", nullable = false, length = 255)
    private String nombreOriginal;

    @Column(name = "nombre_almacenado", nullable = false, unique = true, length = 100)
    private String nombreAlmacenado;

    @Column(name = "tipo_contenido", nullable = false, length = 100)
    private String tipoContenido;

    @Column(name = "tamano_bytes", nullable = false)
    private long tamanoBytes;
}
