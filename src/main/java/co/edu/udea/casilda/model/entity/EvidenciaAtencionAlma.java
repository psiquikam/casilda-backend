package co.edu.udea.casilda.model.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

@Entity
@Table(name = "evidenciaatencionalma")
@Getter
@Setter
@NoArgsConstructor
public class EvidenciaAtencionAlma extends Auditable {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "idatencion", nullable = false, unique = true)
    private AtencionAlmaAph atencion;

    @Column(name = "nombreoriginal", nullable = false, length = 255)
    private String nombreOriginal;

    @Column(name = "nombrealmacenado", nullable = false, unique = true, length = 100)
    private String nombreAlmacenado;

    @Column(name = "tipocontenido", nullable = false, length = 100)
    private String tipoContenido;

    @Column(name = "tamanobytes", nullable = false)
    private Long tamanoBytes;

    @Column(name = "fecharegistro", nullable = false)
    private Instant fechaRegistro;
}
