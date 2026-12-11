package co.edu.udea.casilda.model.enums.seguridad;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/** Estado de la actuación de seguridad. */
@Getter
@RequiredArgsConstructor
public enum EstadoRegistroSeguridad implements CatalogoSeguridad {
    NUEVO("Nuevo / sin gestionar"),
    EN_REVISION("En revisión por analista"),
    SUBSANACION_REQUERIDA("Subsanación requerida"),
    PENDIENTE_VINCULACION("Pendiente de vinculación a caso"),
    VINCULADO_CASO("Vinculado a caso CASILDA"),
    CASO_SOLICITADO("Caso solicitado al Equipo de Atención"),
    ACTUACION_INDEPENDIENTE("Cerrado como actuación independiente"),
    CERRADO("Gestionado y cerrado");

    private final String nombre;
}
