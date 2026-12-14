package co.edu.udea.casilda.service;

import java.util.Set;
import org.springframework.security.core.Authentication;

/**
 * Catálogo de roles de Línea Alma y conjuntos por tipo de acción. Único lugar donde se decide qué rol
 * puede hacer qué dentro de los servicios; la tabla endpoint/endpointrole repite la misma matriz por ruta
 * (database/update_roles_catalogo_linea_alma.sql).
 */
public final class RolesAlma {
    public static final String ADMIN = "ADMIN";
    public static final String APH = "ALMA_APH";
    public static final String PSICOLOGIA = "ALMA_PSICOLOGIA";
    public static final String COORDINACION = "ALMA_COORDINACION";
    public static final String REVISOR = "REVISOR";

    /** Crear, editar, triaje, derivar, tomar, cerrar y evidencias de la atención APH. */
    public static final Set<String> OPERACION_APH = Set.of(ADMIN, APH);
    /** Ver una atención APH. */
    public static final Set<String> LECTURA_ATENCION = Set.of(ADMIN, APH, PSICOLOGIA, COORDINACION, REVISOR);
    /** Ver la bandeja de APH. */
    public static final Set<String> LECTURA_BANDEJA_APH = Set.of(ADMIN, APH, COORDINACION, REVISOR);
    /** Gestionar novedades, intentos, primer contacto, recontactos y casos de Psicología. */
    public static final Set<String> ESCRITURA_PSICOLOGIA = Set.of(ADMIN, PSICOLOGIA);
    /** Ver bandeja, novedades, recontactos, casos y agenda de Psicología. */
    public static final Set<String> LECTURA_PSICOLOGIA = Set.of(ADMIN, PSICOLOGIA, COORDINACION, REVISOR);
    /** Crear y gestionar derivaciones internas y rutas externas. */
    public static final Set<String> ESCRITURA_REMISIONES = Set.of(ADMIN, APH, PSICOLOGIA);
    /** Ver derivaciones internas y rutas externas. */
    public static final Set<String> LECTURA_REMISIONES = Set.of(ADMIN, APH, PSICOLOGIA, COORDINACION, REVISOR);
    /** Roles que ven todo Línea Alma sin ser dueños de la atención. */
    public static final Set<String> LECTURA_GLOBAL = Set.of(ADMIN, PSICOLOGIA, COORDINACION, REVISOR);
    /** Contención post-cierre. */
    public static final Set<String> CONTENCION = Set.of(ADMIN, APH, PSICOLOGIA);
    /** Historial de auditoría. REVISOR es un auditor: lee la auditoría igual que Coordinación. */
    public static final Set<String> AUDITORIA = Set.of(ADMIN, COORDINACION, REVISOR);
    /** Consulta previa de la persona por documento. */
    public static final Set<String> CONSULTA_PREVIA = Set.of(ADMIN, APH, PSICOLOGIA, COORDINACION, REVISOR);

    private RolesAlma() {
    }

    public static boolean tiene(Authentication auth, String rol) {
        return auth != null && auth.getAuthorities().stream()
                .anyMatch(a -> a.getAuthority().equals("ROLE_" + rol));
    }

    public static boolean tieneAlguno(Authentication auth, Set<String> roles) {
        return roles.stream().anyMatch(rol -> tiene(auth, rol));
    }
}
