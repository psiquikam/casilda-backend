package co.edu.udea.casilda.model.entity.seguridad;

import co.edu.udea.casilda.model.entity.Auditable;
import co.edu.udea.casilda.model.entity.Persona;
import co.edu.udea.casilda.model.entity.TipoIdentificacion;
import co.edu.udea.casilda.model.entity.VinculoUdeA;
import co.edu.udea.casilda.model.enums.seguridad.ParticipacionPersonaSeguridad;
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
import jakarta.persistence.UniqueConstraint;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Persona involucrada en un registro: la atendida o una contraparte (víctima o presunto agresor). Los datos se
 * guardan como copia del momento del reporte; {@link #persona} solo se enlaza si ya existía en CASILDA, porque
 * SPyB no crea ni modifica personas (regla Persona ≠ Caso ≠ Actuación).
 */
@Entity
@Table(name = "personaregistroseguridad",
        uniqueConstraints = @UniqueConstraint(name = "uk_personaregistroseguridad_participacion",
                columnNames = {"idregistroseguridad", "participacion"}),
        indexes = @Index(name = "ix_personaregistroseguridad_documento", columnList = "numerodocumento"))
@Getter
@Setter
@NoArgsConstructor
public class PersonaRegistroSeguridad extends Auditable {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "idregistroseguridad", nullable = false)
    private RegistroSeguridad registro;

    @Enumerated(EnumType.STRING)
    @Column(name = "participacion", nullable = false, length = 20)
    private ParticipacionPersonaSeguridad participacion;

    /** Solo contrapartes: ¿se encontró a la persona en el lugar? */
    @Column(name = "encontradaenlugar")
    private Boolean encontradaEnLugar;

    /** Solo contrapartes: ¿se capturaron sus datos? */
    @Column(name = "datoscapturados")
    private Boolean datosCapturados;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "idtipoidentificacion")
    private TipoIdentificacion tipoIdentificacion;

    @Column(name = "numerodocumento", length = 50)
    private String numeroDocumento;

    @Column(name = "primernombre", length = 100)
    private String primerNombre;

    @Column(name = "segundonombre", length = 100)
    private String segundoNombre;

    @Column(name = "primerapellido", length = 100)
    private String primerApellido;

    @Column(name = "segundoapellido", length = 100)
    private String segundoApellido;

    @Column(name = "nombrecompleto", length = 255)
    private String nombreCompleto;

    @Column(name = "telefono", length = 50)
    private String telefono;

    @Column(name = "correo", length = 150)
    private String correo;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "idvinculoudea")
    private VinculoUdeA vinculoUdeA;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "idpersona")
    private Persona persona;
}
