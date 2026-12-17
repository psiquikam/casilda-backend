package co.edu.udea.casilda.model.enums.seguridad;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/** Lo que la UAD le pide a Seguridad dentro de una remisión. */
@Getter
@RequiredArgsConstructor
public enum TipoRequerimientoUad implements CatalogoSeguridad {
    CITACION_TESTIGO("Citación a testigo"),
    AMPLIACION_INFORME("Ampliación de informe operativo"),
    SOLICITUD_EVIDENCIA("Requerimiento de evidencia audiovisual");

    private final String nombre;
}
