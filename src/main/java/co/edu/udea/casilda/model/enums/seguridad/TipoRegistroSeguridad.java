package co.edu.udea.casilda.model.enums.seguridad;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/** Tipo de actuación de seguridad. */
@Getter
@RequiredArgsConstructor
public enum TipoRegistroSeguridad implements CatalogoSeguridad {
    PQRS("PQRS Comunidad universitaria"),
    ALERTA_TEMPRANA("Alerta temprana"),
    NOVEDAD("Novedad de seguridad"),
    INFORME_ACOMPANAMIENTO("Informe de acompañamiento"),
    RONDA_RUTINARIA("Ronda rutinaria"),
    ATENCION_SITUACION_REPORTADA("Atención de una situación reportada");

    private final String nombre;
}
