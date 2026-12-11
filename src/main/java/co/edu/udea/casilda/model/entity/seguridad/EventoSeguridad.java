package co.edu.udea.casilda.model.entity.seguridad;

import co.edu.udea.casilda.model.entity.Auditable;
import co.edu.udea.casilda.model.enums.seguridad.AccionEventoSeguridad;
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
import org.hibernate.annotations.Immutable;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.Map;

/**
 * Historial <strong>append-only</strong> de SPyB (RF-SPB-134). {@code @Immutable} impide que Hibernate emita
 * UPDATE y ningún servicio borra eventos: una corrección se registra como un evento nuevo. Complementa a
 * {@link Auditable}, que solo conserva la última modificación de cada fila.
 */
@Entity
@Immutable
@Table(name = "eventoseguridad", indexes = {
        @Index(name = "ix_eventoseguridad_registro", columnList = "idregistroseguridad, fecha"),
        @Index(name = "ix_eventoseguridad_referencia", columnList = "referencia")
})
@Getter
@Setter
@NoArgsConstructor
public class EventoSeguridad extends Auditable {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "idregistroseguridad", updatable = false)
    private RegistroSeguridad registro;

    /** Consecutivo del objeto afectado (registro, orden, solicitud de cámaras...). */
    @Column(name = "referencia", nullable = false, length = 30, updatable = false)
    private String referencia;

    @Enumerated(EnumType.STRING)
    @Column(name = "accion", nullable = false, length = 40, updatable = false)
    private AccionEventoSeguridad accion;

    @Column(name = "fecha", nullable = false, updatable = false)
    private Instant fecha;

    /** Nombre de quien actuó, guardado como texto para que el historial no cambie si el usuario se desactiva. */
    @Column(name = "actor", nullable = false, length = 255, updatable = false)
    private String actor;

    @Column(name = "estado_anterior", length = 40, updatable = false)
    private String estadoAnterior;

    @Column(name = "estado_nuevo", length = 40, updatable = false)
    private String estadoNuevo;

    @Column(name = "detalle", length = 1000, updatable = false)
    private String detalle;

    /** Campos que cambiaron: {@code {"campo": {"antes": ..., "despues": ...}}}. Sin datos personales. */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "cambios", columnDefinition = "jsonb", updatable = false)
    private Map<String, Object> cambios;
}
