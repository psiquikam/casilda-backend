package co.edu.udea.casilda.model.enums.seguridad;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/** ¿Hay cámaras que cubran el lugar? */
@Getter
@RequiredArgsConstructor
public enum RespuestaCamaras implements CatalogoSeguridad {
    SI("Sí"),
    NO("No"),
    PENDIENTE_VERIFICACION("Pendiente de verificación");

    private final String nombre;
}
