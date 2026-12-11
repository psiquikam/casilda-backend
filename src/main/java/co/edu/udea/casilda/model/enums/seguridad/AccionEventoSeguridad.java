package co.edu.udea.casilda.model.enums.seguridad;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/** Acción registrada en el historial append-only de SPyB. */
@Getter
@RequiredArgsConstructor
public enum AccionEventoSeguridad implements CatalogoSeguridad {
    CREACION("Creación"),
    EVIDENCIA_ADJUNTA("Evidencia adjunta"),
    EVIDENCIA_DESCARGADA("Evidencia descargada");

    private final String nombre;
}
