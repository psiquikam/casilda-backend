package co.edu.udea.casilda.service;

import lombok.Getter;
import lombok.Setter;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Reglas de la fase 3 que cambian lo que ya hacía el servidor y por eso no pueden activarse solas.
 *
 * Cada una va con una bandera del frontend (environment.lineaAlma.bloques). Mientras la bandera del
 * frontend esté apagada, la pantalla no tiene cómo cumplir la regla nueva: se encienden juntas, en el
 * mismo despliegue. Los campos nuevos no dependen de esto: el servidor los admite siempre.
 */
@Component
@Getter
@Setter
public class ReglasFase3Alma {
    /**
     * Bandera «contactoEfectivo»: Psicología no registra el primer contacto ni remisiones sobre una
     * novedad hasta que hay contacto efectivo y la atención inicia.
     */
    @Value("${app.alma.fase3.contacto-efectivo:false}")
    private boolean contactoEfectivo;

    /** Bandera «controlesVioleta»: no se abre otra remisión a un destino que ya tiene una abierta. */
    @Value("${app.alma.fase3.controles-violeta:false}")
    private boolean controlesVioleta;

    /** Bandera «seguimientosEnBandeja»: la bandeja de Psicología mezcla los controles programados. */
    @Value("${app.alma.fase3.seguimientos-en-bandeja:false}")
    private boolean seguimientosEnBandeja;
}
