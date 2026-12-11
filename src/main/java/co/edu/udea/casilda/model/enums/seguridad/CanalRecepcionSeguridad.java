package co.edu.udea.casilda.model.enums.seguridad;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/** Canal por el que llegó la actuación. */
@Getter
@RequiredArgsConstructor
public enum CanalRecepcionSeguridad implements CatalogoSeguridad {
    TELEFONO_219_64_19("Línea de seguridad 219-64-19"),
    CORREO_ELECTRONICO("Correo institucional"),
    PRESENCIAL("Atención presencial en puesto de control"),
    REVISION_INTERNA("Ronda operativa / detección en campo"),
    OTRO("Otro canal autorizado");

    private final String nombre;
}
