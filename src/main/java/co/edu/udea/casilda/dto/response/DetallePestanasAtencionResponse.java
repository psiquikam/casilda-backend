package co.edu.udea.casilda.dto.response;

import java.time.LocalDateTime;
import java.util.List;

public record DetallePestanasAtencionResponse(boolean logroAcuerdo, List<Apreciacion> apreciaciones,
        List<Ruta> rutas, List<Remision> remisiones) {
    public record Apreciacion(Integer idTipoApreciacion, String descripcion) {}
    public record Ruta(Integer idTipoRutaActivacion, Integer idRutaActivacion, String cual) {}
    public record Remision(Integer idTipoRemision, String tipo, String cual, LocalDateTime fecha) {}
}
