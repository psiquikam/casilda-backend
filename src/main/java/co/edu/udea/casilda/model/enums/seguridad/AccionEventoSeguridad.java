package co.edu.udea.casilda.model.enums.seguridad;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/** Acción registrada en el historial append-only de SPyB. */
@Getter
@RequiredArgsConstructor
public enum AccionEventoSeguridad implements CatalogoSeguridad {
    CREACION("Creación"),
    EVIDENCIA_ADJUNTA("Evidencia adjunta"),
    EVIDENCIA_DESCARGADA("Evidencia descargada"),
    SOLICITUD_RADICADA("Solicitud de acompañamiento radicada"),
    SOLICITUD_ASIGNADA("Responsable operativo asignado"),
    CONSULTA_PERSONA("Consulta de persona por documento");

    private final String nombre;
}
