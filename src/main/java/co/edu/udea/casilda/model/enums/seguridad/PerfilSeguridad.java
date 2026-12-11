package co.edu.udea.casilda.model.enums.seguridad;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/** Perfil SPyB del usuario en sesión, derivado de sus roles (nunca del cuerpo de la petición). */
@Getter
@RequiredArgsConstructor
public enum PerfilSeguridad implements CatalogoSeguridad {
    ANALISTA("Analista de riesgos"),
    COORDINACION("Coordinación de seguridad"),
    CENTRAL("Central de monitoreo"),
    ADMIN("Administración");

    private final String nombre;
}
