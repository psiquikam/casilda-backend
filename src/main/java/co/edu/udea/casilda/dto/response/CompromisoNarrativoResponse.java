package co.edu.udea.casilda.dto.response;

import java.time.LocalDateTime;
import java.util.UUID;

public record CompromisoNarrativoResponse(UUID id, String responsable, String descripcion,
        LocalDateTime fechaCompromiso, Integer idGrupoProfesional, String nombreGrupoProfesional) {}
