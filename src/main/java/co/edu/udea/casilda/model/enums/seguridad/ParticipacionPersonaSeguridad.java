package co.edu.udea.casilda.model.enums.seguridad;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/** Papel de una persona dentro del registro: la atendida o una contraparte. */
@Getter
@RequiredArgsConstructor
public enum ParticipacionPersonaSeguridad implements CatalogoSeguridad {
    ATENDIDA("Persona atendida"),
    VICTIMA("Víctima (contraparte)"),
    PRESUNTO_AGRESOR("Presunto agresor (contraparte)");

    private final String nombre;
}
