package co.edu.udea.casilda.dto.response.seguridad;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Metadatos de un archivo adjunto; el contenido se descarga por su propia ruta.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class EvidenciaSeguridadResponse {
    private Long id;
    private String nombre;
    private long tamano;
    private String tipo;
}
