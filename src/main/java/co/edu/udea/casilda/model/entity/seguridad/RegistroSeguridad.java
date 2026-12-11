package co.edu.udea.casilda.model.entity.seguridad;

import co.edu.udea.casilda.model.entity.Auditable;
import co.edu.udea.casilda.model.entity.Campus;
import co.edu.udea.casilda.model.entity.Caso;
import co.edu.udea.casilda.model.entity.SolicitudAtencion;
import co.edu.udea.casilda.model.enums.seguridad.CanalRecepcionSeguridad;
import co.edu.udea.casilda.model.enums.seguridad.EstadoRegistroSeguridad;
import co.edu.udea.casilda.model.enums.seguridad.ParticipacionPersonaSeguridad;
import co.edu.udea.casilda.model.enums.seguridad.PerfilSeguridad;
import co.edu.udea.casilda.model.enums.seguridad.RolPersonaReportada;
import co.edu.udea.casilda.model.enums.seguridad.TipoEvidenciaSeguridad;
import co.edu.udea.casilda.model.enums.seguridad.TipoRegistroSeguridad;
import jakarta.persistence.CascadeType;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Embedded;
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
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.BatchSize;

import java.time.Instant;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Actuación de Seguridad a Personas y Bienes. Es independiente de {@code Caso}: un registro puede cerrarse sin
 * generar caso y, si se vincula, solo guarda la referencia (regla Persona ≠ Caso ≠ Actuación). Quién lo creó y
 * cuándo lo dan las columnas de {@link Auditable}; el historial de acciones vive en {@link EventoSeguridad}.
 */
@Entity
@Table(name = "registroseguridad", indexes = {
        @Index(name = "ix_registroseguridad_estado", columnList = "estado, fechareporte"),
        @Index(name = "ix_registroseguridad_creador", columnList = "created_by, fechareporte")
})
@Getter
@Setter
@NoArgsConstructor
public class RegistroSeguridad extends Auditable {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "consecutivo", nullable = false, unique = true, length = 20, updatable = false)
    private String consecutivo;

    @Version
    @Column(name = "version", nullable = false)
    private Long version;

    @Enumerated(EnumType.STRING)
    @Column(name = "tiporegistro", nullable = false, length = 40)
    private TipoRegistroSeguridad tipoRegistro;

    @Enumerated(EnumType.STRING)
    @Column(name = "canalrecepcion", nullable = false, length = 40)
    private CanalRecepcionSeguridad canalRecepcion;

    @Enumerated(EnumType.STRING)
    @Column(name = "estado", nullable = false, length = 40)
    private EstadoRegistroSeguridad estado;

    /** Perfil con el que se registró (Central, analista...), tomado de la sesión. */
    @Enumerated(EnumType.STRING)
    @Column(name = "origen", nullable = false, length = 20, updatable = false)
    private PerfilSeguridad origen;

    /** Fecha y hora de registro: la asigna el servidor. */
    @Column(name = "fechareporte", nullable = false, updatable = false)
    private Instant fechaReporte;

    /** Fecha y hora de los hechos: la escribe quien reporta. */
    @Column(name = "fechahorahechos")
    private Instant fechaHoraHechos;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "idcampus")
    private Campus campus;

    @Column(name = "lugarhechos", nullable = false, length = 255)
    private String lugarHechos;

    @Column(name = "descripcionhechos", nullable = false, columnDefinition = "text")
    private String descripcionHechos;

    @Enumerated(EnumType.STRING)
    @Column(name = "rolpersona", nullable = false, length = 30)
    private RolPersonaReportada rolPersona;

    /** Cédula y nombre en texto: el registro sigue identificable si el funcionario se retira (RF-SPB-009). */
    @Column(name = "cedulareportante", nullable = false, length = 50)
    private String cedulaReportante;

    @Column(name = "nombrereportante", nullable = false, length = 255)
    private String nombreReportante;

    @Column(name = "cargoreportante", length = 100)
    private String cargoReportante;

    @Embedded
    private ConsentimientoRutaVioleta consentimiento = new ConsentimientoRutaVioleta();

    @Embedded
    private ActuacionSeguridad actuacion;

    @ElementCollection(fetch = FetchType.LAZY)
    @CollectionTable(name = "tipoevidenciaregistroseguridad",
            joinColumns = @JoinColumn(name = "idregistroseguridad"))
    @Enumerated(EnumType.STRING)
    @Column(name = "tipoevidencia", nullable = false, length = 30)
    @BatchSize(size = 50)
    private Set<TipoEvidenciaSeguridad> tiposEvidencia = EnumSet.noneOf(TipoEvidenciaSeguridad.class);

    @Column(name = "observacionescentral", columnDefinition = "text")
    private String observacionesCentral;

    // Decisión del analista: vinculación a un caso existente o cierre como actuación independiente.
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "idcaso")
    private Caso caso;

    @Column(name = "criteriovinculacion", columnDefinition = "text")
    private String criterioVinculacion;

    @Column(name = "fechavinculacion")
    private Instant fechaVinculacion;

    @Column(name = "usuariovinculacion", length = 255)
    private String usuarioVinculacion;

    // Subsanación pedida a quien registró. Con DEFAULT para que ddl-auto pueda agregarla a una tabla con filas.
    @Column(name = "solicitasubsanacion", nullable = false, columnDefinition = "boolean default false not null")
    private boolean solicitaSubsanacion;

    @Column(name = "motivosubsanacion", columnDefinition = "text")
    private String motivoSubsanacion;

    @Column(name = "fechasubsanacion")
    private Instant fechaSubsanacion;

    /** Clasificación del analista al crear el caso. */
    @Column(name = "esvbg")
    private Boolean esVbg;

    /** Códigos de MODALIDADES_VIOLENCIA del front (por ejemplo {@code psicologica}). */
    @ElementCollection(fetch = FetchType.LAZY)
    @CollectionTable(name = "categoriavbgregistroseguridad", joinColumns = @JoinColumn(name = "idregistroseguridad"))
    @Column(name = "categoria", nullable = false, length = 60)
    @BatchSize(size = 50)
    private Set<String> categoriasVbg = new LinkedHashSet<>();

    /** Solicitud que se radicó al Equipo de Atención con {@code crear-caso}; el caso lo abre ese equipo. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "idsolicitudatencion")
    private SolicitudAtencion solicitudAtencion;

    @OneToMany(mappedBy = "registro", fetch = FetchType.LAZY)
    @OrderBy("fecha ASC, id ASC")
    @BatchSize(size = 50)
    private List<ObservacionRegistroSeguridad> observaciones = new ArrayList<>();

    @OneToMany(mappedBy = "registro", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.LAZY)
    @BatchSize(size = 50)
    private List<PersonaRegistroSeguridad> personas = new ArrayList<>();

    @OneToMany(mappedBy = "registro", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.LAZY)
    @OrderBy("id ASC")
    @BatchSize(size = 50)
    private List<EvidenciaRegistroSeguridad> evidencias = new ArrayList<>();

    public void agregarPersona(final PersonaRegistroSeguridad persona) {
        persona.setRegistro(this);
        personas.add(persona);
    }

    public void agregarEvidencia(final EvidenciaRegistroSeguridad evidencia) {
        evidencia.setRegistro(this);
        evidencias.add(evidencia);
    }

    public Optional<PersonaRegistroSeguridad> persona(final ParticipacionPersonaSeguridad participacion) {
        return personas.stream().filter(p -> p.getParticipacion() == participacion).findFirst();
    }
}
