package co.edu.udea.casilda.model.entity.seguridad;

import co.edu.udea.casilda.model.entity.Auditable;
import co.edu.udea.casilda.model.enums.seguridad.DestinoRemisionSeguridad;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

@Entity
@Table(name = "remisionseguridad", indexes = {
        @Index(name = "ix_remisionseguridad_registro", columnList = "idregistroseguridad"),
        @Index(name = "ix_remisionseguridad_destino", columnList = "destino, fecharemision")})
@Getter
@Setter
@NoArgsConstructor
public class RemisionSeguridad extends Auditable {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "idregistroseguridad", nullable = false, updatable = false)
    private RegistroSeguridad registro;

    @Enumerated(EnumType.STRING)
    @Column(name = "destino", nullable = false, updatable = false, length = 30)
    private DestinoRemisionSeguridad destino;

    @Column(name = "motivo", nullable = false, updatable = false, length = 1000)
    private String motivo;

    @Column(name = "fecharemision", nullable = false, updatable = false)
    private Instant fechaRemision;

    @Column(name = "usuarioremitente", nullable = false, updatable = false, length = 255)
    private String usuarioRemitente;

    @Column(name = "estadoremision", nullable = false, length = 30)
    private String estadoRemision = "ENVIADA";

    @Column(name = "consecutivorecibidouad", length = 30)
    private String consecutivoRecibidoUad;

    @Column(name = "radicadodisciplinariouad", length = 100)
    private String radicadoDisciplinarioUad;

    @Column(name = "estadoprocesouad", length = 100)
    private String estadoProcesoUad;

    @Column(name = "entidadexterna", length = 100)
    private String entidadExterna;

    @Column(name = "medionotificacion", length = 100)
    private String medioNotificacion;
}
