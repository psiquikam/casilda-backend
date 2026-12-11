package co.edu.udea.casilda.dto.response;

import co.edu.udea.casilda.model.entity.SeguimientoRemisionAlma;

import java.time.Instant;
import java.util.Comparator;
import java.util.List;

public record SeguimientoRemisionAlmaResponse(String idSeguimiento, Instant fechaHora, String novedad,
        String observaciones, String autor) {
    public static SeguimientoRemisionAlmaResponse desde(SeguimientoRemisionAlma seguimiento) {
        return new SeguimientoRemisionAlmaResponse("SEG-%04d".formatted(seguimiento.getId()),
                seguimiento.getFechaHora(), seguimiento.getNovedad(), seguimiento.getObservaciones(),
                seguimiento.getAutor().getNombre());
    }

    public static List<SeguimientoRemisionAlmaResponse> desde(List<SeguimientoRemisionAlma> seguimientos) {
        return seguimientos.stream()
                .sorted(Comparator.comparing(SeguimientoRemisionAlma::getFechaHora)
                        .thenComparing(SeguimientoRemisionAlma::getId))
                .map(SeguimientoRemisionAlmaResponse::desde).toList();
    }
}
