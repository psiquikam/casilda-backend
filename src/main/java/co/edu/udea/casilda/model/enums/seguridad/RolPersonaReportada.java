package co.edu.udea.casilda.model.enums.seguridad;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/** Rol de la persona atendida en la actuación. */
@Getter
@RequiredArgsConstructor
public enum RolPersonaReportada implements CatalogoSeguridad {
    VICTIMA("Víctima / persona afectada"),
    PRESUNTO_AGRESOR("Presunto agresor / persona señalada"),
    OTRO_INTERVINIENTE("Otro interviniente / testigo");

    private final String nombre;
}
