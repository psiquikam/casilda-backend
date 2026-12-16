package co.edu.udea.casilda.model.entity.uad;

import co.edu.udea.casilda.model.entity.Auditable;
import co.edu.udea.casilda.model.enums.uad.ActorRuta;
import co.edu.udea.casilda.model.enums.uad.EquipoUad;
import co.edu.udea.casilda.model.enums.uad.FaseUad;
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

import java.time.Instant;
import java.util.UUID;

/**
 * Remisión de un caso UAD a otro actor de la Ruta Violeta (P5, entrega 4). No finaliza la gestión UAD ni cambia el
 * {@code casoId} CASILDA.
 *
 * <p>Por ahora solo se registra: ningún módulo destino la lee todavía, así que queda en
 * {@code PENDIENTE_RECEPCION}. Cuando el actor destino tenga bandeja de remisiones, la leerá de esta tabla y
 * cambiará {@code estadoRecepcion}.</p>
 */
@Entity
@Table(name = "uad_remision_ruta", indexes = @Index(name = "ix_uad_remision_ruta_caso", columnList = "iduadcaso, fecha"))
@Getter
@Setter
@NoArgsConstructor
public class UadRemisionRuta extends Auditable {

    public static final String PENDIENTE_RECEPCION = "PENDIENTE_RECEPCION";

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "iduadcaso", nullable = false, updatable = false)
    private UadCaso casoUad;

    /** ID de caso CASILDA en el momento de la remisión (se conserva). */
    @Column(name = "caso_id", nullable = false, length = 40, updatable = false)
    private String casoId;

    @Enumerated(EnumType.STRING)
    @Column(name = "actor_destino", nullable = false, length = 20, updatable = false)
    private ActorRuta actorDestino;

    @Column(name = "motivo", nullable = false, columnDefinition = "text", updatable = false)
    private String motivo;

    @Column(name = "fecha", nullable = false, updatable = false)
    private Instant fecha;

    @Column(name = "profesional", length = 200, updatable = false)
    private String profesional;

    @Enumerated(EnumType.STRING)
    @Column(name = "equipo", length = 10, updatable = false)
    private EquipoUad equipo;

    @Enumerated(EnumType.STRING)
    @Column(name = "fase", nullable = false, length = 12, updatable = false)
    private FaseUad fase;

    @Column(name = "estado_recepcion", nullable = false, length = 25)
    private String estadoRecepcion = PENDIENTE_RECEPCION;
}
