package co.edu.udea.casilda.model.enums.seguridad;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/** Respuesta Sí / No / No aplica de la descripción de la actuación. */
@Getter
@RequiredArgsConstructor
public enum RespuestaSiNoNa implements CatalogoSeguridad {
    SI("Sí"),
    NO("No"),
    NO_APLICA("No aplica");

    private final String nombre;
}
