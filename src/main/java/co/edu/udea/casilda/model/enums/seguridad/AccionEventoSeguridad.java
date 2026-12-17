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
    CONSULTA_PERSONA("Consulta de persona por documento"),
    CONSULTA_FICHA("Consulta de la ficha"),
    CONSULTA_SUGERENCIAS("Consulta de casos por documento"),
    REVISION_INICIADA("Revisión iniciada"),
    OBSERVACION("Observación agregada"),
    VINCULACION_CASO("Vinculación a caso"),
    ACTUACION_INDEPENDIENTE("Cierre como actuación independiente"),
    SUBSANACION_SOLICITADA("Subsanación solicitada"),
    CASO_SOLICITADO("Caso solicitado al Equipo de Atención"),
    REMISION("Remisión a otra área o entidad"),
    REQUERIMIENTO_UAD("Requerimiento de la UAD");

    private final String nombre;
}
