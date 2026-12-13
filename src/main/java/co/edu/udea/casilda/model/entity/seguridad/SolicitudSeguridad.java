package co.edu.udea.casilda.model.entity.seguridad;

import co.edu.udea.casilda.model.entity.Auditable;
import co.edu.udea.casilda.model.entity.SolicitudAtencion;
import co.edu.udea.casilda.model.enums.seguridad.PerfilSeguridad;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

/**
 * Datos de SPyB sobre una solicitud de acompañamiento. Que exista la fila significa que la solicitud se radicó
 * desde SPyB (D3: el origen sale del rol de la sesión, nunca del cliente). La asignación es el responsable
 * operativo de Seguridad y no toca el reparto del Equipo de Atención.
 */
@Entity
@Table(name = "solicitudacompanamientoseguridad")
@Getter
@Setter
@NoArgsConstructor
public class SolicitudSeguridad extends Auditable {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "idsolicitudatencion", nullable = false, unique = true, updatable = false)
    private SolicitudAtencion solicitud;

    @Version
    @Column(name = "version", nullable = false)
    private Long version;

    @Enumerated(EnumType.STRING)
    @Column(name = "registradapor", nullable = false, length = 20, updatable = false)
    private PerfilSeguridad registradaPor;

    @Column(name = "nombreregistro", nullable = false, length = 255, updatable = false)
    private String nombreRegistro;

    @Column(name = "responsablenombre", length = 255)
    private String responsableNombre;

    @Column(name = "responsablecargo", length = 150)
    private String responsableCargo;

    @Column(name = "responsablecorreo", length = 150)
    private String responsableCorreo;

    @Column(name = "responsablecelular", length = 12)
    private String responsableCelular;

    @Enumerated(EnumType.STRING)
    @Column(name = "asignadapor", length = 20)
    private PerfilSeguridad asignadaPor;

    @Column(name = "fechaasignacion")
    private Instant fechaAsignacion;
}
