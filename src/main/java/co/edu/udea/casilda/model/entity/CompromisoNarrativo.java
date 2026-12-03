package co.edu.udea.casilda.model.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Data;
import java.time.LocalDateTime;
import java.util.UUID;

@Entity
@Table(name = "compromiso_narrativo_atencion")
@Data
public class CompromisoNarrativo {
    @Id
    private UUID id;
    @Column(name = "idatencion", nullable = false)
    private Long idAtencion;
    @Column(nullable = false)
    private String responsable;
    @Column(nullable = false, columnDefinition = "text")
    private String descripcion;
    @Column(name = "fechacompromiso", nullable = false)
    private LocalDateTime fechaCompromiso;
    @Column(name = "idgrupoprofesional")
    private Integer idGrupoProfesional;
}
