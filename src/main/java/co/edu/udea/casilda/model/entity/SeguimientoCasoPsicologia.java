package co.edu.udea.casilda.model.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.Check;

import java.time.Instant;

/** Seguimiento (control) de un caso de Psicología de Línea Alma. No se edita ni se borra. */
@Entity
@Table(name = "seguimientocasopsicologia",
        uniqueConstraints = @UniqueConstraint(name = "uk_seguimientocasopsicologia_numero",
                columnNames = {"idcasopsicologia", "numero"}))
@Check(constraints = "numero > 0 AND tipo IN ('REGULAR', 'POST_CIERRE')"
        + " AND (valoracionriesgo IS NULL OR valoracionriesgo IN ('ALTO', 'MEDIO', 'BAJO'))"
        + " AND (recordatorioestado IS NULL OR recordatorioestado IN ('PENDIENTE', 'ENVIADO', 'FALLIDO', 'SIN_CORREO'))")
@Getter
@Setter
@NoArgsConstructor
public class SeguimientoCasoPsicologia extends Auditable {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "idcasopsicologia", nullable = false, updatable = false)
    private CasoPsicologia caso;

    @Column(nullable = false, updatable = false)
    private Integer numero;

    @Column(nullable = false, length = 15, updatable = false)
    private String tipo;

    @Column(nullable = false, updatable = false)
    private Instant fecha;

    @Column(nullable = false, length = 3000, updatable = false)
    private String nota;

    @Column(name = "valoracionriesgo", length = 10, updatable = false)
    private String valoracionRiesgo;

    @Column(name = "deseacontinuar", nullable = false, updatable = false)
    private boolean deseaContinuar;

    @Column(name = "proximocontrol", updatable = false)
    private Instant proximoControl;

    /** Provisional: hoy no se envía ningún correo. PENDIENTE si hay correo personal, SIN_CORREO si no. */
    @Column(name = "recordatorioestado", length = 15)
    private String recordatorioEstado;

    @Column(name = "recordatoriocorreo", length = 150)
    private String recordatorioCorreo;

    @Column(name = "recordatoriofechaenvio")
    private Instant recordatorioFechaEnvio;

    /** Formulario Violeta tal como quedó en este control. Nulo en los seguimientos sin registro. */
    @org.hibernate.annotations.JdbcTypeCode(org.hibernate.type.SqlTypes.JSON)
    @Column(columnDefinition = "jsonb", updatable = false)
    private com.fasterxml.jackson.databind.JsonNode registro;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "idautor", nullable = false, updatable = false)
    private Usuario autor;
}
