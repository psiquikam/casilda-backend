package co.edu.udea.casilda.dto.response.seguridad;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Contadores de las pestañas de la bandeja del analista. Acompañamientos, cámaras, remisiones y UAD quedan en
 * cero hasta que existan esos módulos (fases F5 a F7).
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ConteosBandejaResponse {
    private long nuevos;
    private long enRevision;
    private long pendienteVinculacion;
    private long acompanamientos;
    private long camaras;
    private long remisiones;
    private long uad;
}
