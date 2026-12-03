package co.edu.udea.casilda.dto.response;

public record PresuntoAgresorCasoResponse(Long id, String primerNombre, String segundoNombre, String primerApellido,
        String segundoApellido, Integer idVinculoUniversidad, String vinculoUniversidad,
        String cualVinculoUniversidad, Integer idVinculoVictima, String vinculoVictima,
        String cualVinculoVictima) {}
