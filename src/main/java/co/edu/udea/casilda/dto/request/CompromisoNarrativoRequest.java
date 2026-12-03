package co.edu.udea.casilda.dto.request;

import lombok.Data;
import java.time.LocalDateTime;
import java.util.UUID;

@Data
public class CompromisoNarrativoRequest {
    private UUID id;
    private String responsable;
    private String descripcion;
    private LocalDateTime fechaCompromiso;
    private Integer idGrupoProfesional;
}
