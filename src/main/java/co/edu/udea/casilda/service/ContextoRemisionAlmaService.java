package co.edu.udea.casilda.service;

import co.edu.udea.casilda.exception.AtencionAlmaException;
import co.edu.udea.casilda.model.entity.AtencionAlmaAph;
import co.edu.udea.casilda.model.entity.Caso;
import co.edu.udea.casilda.model.entity.CasoPsicologia;
import co.edu.udea.casilda.model.entity.DerivacionInternaAlma;
import co.edu.udea.casilda.model.entity.RutaExternaAlma;
import co.edu.udea.casilda.model.entity.Usuario;
import co.edu.udea.casilda.repository.CasoPsicologiaRepository;
import co.edu.udea.casilda.repository.CasoRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class ContextoRemisionAlmaService {
    private final AtencionAlmaService atenciones;
    private final CasoRepository casos;
    private final AuditoriaCasoService auditoriaCaso;
    private final CasoPsicologiaRepository casosPsicologia;
    private final AuditoriaCasoPsicologiaService auditoriaPsicologia;
    private final JdbcTemplate jdbc;
    private final ReglasFase3Alma reglas;

    /** Regla de la bandera controlesVioleta: no se abre otra remisión al mismo destino si hay una abierta. */
    boolean rechazarDuplicadas() {
        return reglas.isControlesVioleta();
    }

    /** Quién registra la remisión, desde qué submódulo y en qué control. */
    record Origen(Usuario autor, String perfil, Integer numeroControl) {}

    /** El caso con todas sus atenciones vinculadas; una atención sin caso solo se ve a sí misma. */
    record Ambito(List<Long> atenciones, Long idCasoPsicologia) {}

    /**
     * El perfil se deriva del rol y no se rechaza: Psicología siempre es PSICOLOGIA y APH siempre es APH.
     * Solo ADMIN, que opera en los dos submódulos, usa el valor que llega; sin valor queda PSICOLOGIA
     * cuando la atención ya fue derivada (o el contexto es un caso) y APH en otro caso.
     */
    Origen origen(ObjectNode datos, Contexto contexto, Authentication auth) {
        atenciones.validarTipo(datos, "perfilOrigen", JsonNode::isTextual, "");
        String pedido = datos.path("perfilOrigen").asText(null);
        if (pedido != null && !"APH".equals(pedido) && !"PSICOLOGIA".equals(pedido)) {
            throw atenciones.validacion(Map.of("perfilOrigen", "Seleccione APH o PSICOLOGIA."));
        }
        JsonNode control = datos.get("numeroControl");
        Integer numeroControl = null;
        if (control != null && !control.isNull()) {
            if (!control.isIntegralNumber() || !control.canConvertToInt() || control.intValue() < 1) {
                throw atenciones.validacion(Map.of("numeroControl", "Indique un número de control desde 1."));
            }
            numeroControl = control.intValue();
        }
        boolean psicologia = RolesAlma.tiene(auth, RolesAlma.PSICOLOGIA);
        boolean aph = RolesAlma.tiene(auth, RolesAlma.APH);
        boolean derivada = contexto.atencion() == null || contexto.atencion().getFechaDerivacion() != null;
        String perfil;
        if (psicologia && !aph) {
            perfil = "PSICOLOGIA";
        } else if (aph && !psicologia) {
            perfil = "APH";
        } else if (pedido != null) {
            perfil = pedido;
        } else {
            perfil = derivada ? "PSICOLOGIA" : "APH";
        }
        Usuario autor = atenciones.usuario(auth);
        AtencionAlmaAph atencion = contexto.atencion();
        if (reglas.isContactoEfectivo() && "PSICOLOGIA".equals(perfil) && atencion != null
                && "PENDIENTE_PSICOLOGIA".equals(atencion.getEstado())) {
            if (atencion.getTomadaPorPsicologia() == null
                    || !atencion.getTomadaPorPsicologia().getId().equals(autor.getId())) {
                throw new AtencionAlmaException(HttpStatus.UNPROCESSABLE_ENTITY, "NOVEDAD_NO_TOMADA",
                        "Tome la novedad antes de registrar remisiones.", Map.of());
            }
            if (!atencion.getDatos().path("psicologia").path("atencionIniciada").asBoolean(false)) {
                throw new AtencionAlmaException(HttpStatus.UNPROCESSABLE_ENTITY, "ATENCION_NO_INICIADA",
                        "Registre el contacto efectivo e inicie la atención antes de remitir.", Map.of());
            }
        }
        return new Origen(autor, perfil, numeroControl);
    }

    Ambito ambito(Contexto contexto) {
        Long caso = contexto.idCasoPsicologia();
        if (caso == null && contexto.atencion() != null) {
            List<Long> casosVinculados = jdbc.queryForList("""
                    SELECT idcasopsicologia FROM primercontactopsicologia
                    WHERE idatencion = ? AND idcasopsicologia IS NOT NULL
                    UNION
                    SELECT idcasopsicologia FROM resolucionrecontactopsicologia
                    WHERE idatencion = ? AND idcasopsicologia IS NOT NULL
                    """, Long.class, contexto.atencion().getId(), contexto.atencion().getId());
            caso = casosVinculados.isEmpty() ? null : casosVinculados.getFirst();
        }
        if (caso == null) {
            return new Ambito(contexto.atencion() == null ? List.of() : List.of(contexto.atencion().getId()), null);
        }
        return new Ambito(jdbc.queryForList("""
                SELECT idatencion FROM primercontactopsicologia WHERE idcasopsicologia = ?
                UNION
                SELECT idatencion FROM resolucionrecontactopsicologia WHERE idcasopsicologia = ?
                """, Long.class, caso, caso), caso);
    }

    AtencionAlmaException remisionYaAbierta(String idRemision, String perfilOrigen) {
        return new AtencionAlmaException(HttpStatus.CONFLICT, "REMISION_YA_ABIERTA",
                "Ya hay una remisión abierta a ese destino. Agregue una novedad a la existente.",
                Map.of("idRemision", idRemision, "perfilOrigen", perfilOrigen == null ? "APH" : perfilOrigen));
    }

    /** Texto de «Otra» comparable: sin mayúsculas ni espacios sobrantes. */
    static String normalizar(String texto) {
        return texto == null ? "" : texto.trim().replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
    }

    record Contexto(AtencionAlmaAph atencion, CasoPsicologia casoPsicologia, Caso caso, String codigo) {
        Long idCasoPsicologia() {
            return casoPsicologia == null ? null : casoPsicologia.getId();
        }

        void asociar(DerivacionInternaAlma derivacion) {
            derivacion.setAtencion(atencion);
            derivacion.setIdCasoPsicologia(idCasoPsicologia());
            derivacion.setCodigoCasoPsicologia(casoPsicologia == null ? null : codigo);
            derivacion.setCaso(caso);
        }

        void asociar(RutaExternaAlma ruta) {
            ruta.setAtencion(atencion);
            ruta.setIdCasoPsicologia(idCasoPsicologia());
            ruta.setCodigoCasoPsicologia(casoPsicologia == null ? null : codigo);
            ruta.setCaso(caso);
        }
    }

    Contexto resolver(String tipo, String codigo, Authentication auth, boolean bloquear) {
        if (!Set.of("ATENCION_APH", "CASO").contains(tipo == null ? "" : tipo)) {
            throw atenciones.validacion(Map.of("tipoContexto", "Seleccione una atención APH o un caso."));
        }
        if (!StringUtils.hasText(codigo)) {
            throw atenciones.validacion(Map.of("idContexto", "Indique el contexto."));
        }
        if ("ATENCION_APH".equals(tipo)) {
            AtencionAlmaAph atencion = atenciones.buscar(codigo, bloquear);
            // Lectura: quien puede ver la atención. Escritura: ADMIN, APH dueño, o Psicología si ya fue derivada.
            boolean psicologia = RolesAlma.tiene(auth, RolesAlma.PSICOLOGIA) && atencion.getFechaDerivacion() != null;
            boolean permitido = bloquear
                    ? psicologia || atenciones.puedeGestionarComoAph(atencion, auth)
                    : atenciones.puedeConsultarRutas(atencion, auth);
            if (!permitido) {
                throw denegado();
            }
            if (bloquear) {
                atenciones.verificarAbiertaParaRutas(atencion);
            }
            return new Contexto(atencion, null, null, codigo);
        }
        if (!RolesAlma.tieneAlguno(auth, bloquear ? RolesAlma.ESCRITURA_PSICOLOGIA : RolesAlma.LECTURA_PSICOLOGIA)) {
            throw denegado();
        }
        var propio = bloquear ? casosPsicologia.findWithLockByCodigo(codigo) : casosPsicologia.findByCodigo(codigo);
        var legado = bloquear ? casos.findByCodigoForUpdate(codigo) : casos.findByCodigo(codigo);
        if (propio.isPresent() && legado.isPresent()) {
            throw new IllegalStateException("El código de caso existe en dos tablas");
        }
        if (propio.isEmpty() && legado.isEmpty()) {
            throw new AtencionAlmaException(HttpStatus.NOT_FOUND, "CASO_NO_ENCONTRADO",
                    "No se encontró el caso.", Map.of());
        }
        return new Contexto(null, propio.orElse(null), legado.orElse(null), codigo);
    }

    void registrarEvento(Contexto contexto, Authentication auth, String accion, Instant fecha) {
        Usuario actor = atenciones.usuario(auth);
        if (contexto.atencion() != null) {
            atenciones.registrarEvento(contexto.atencion(), actor, accion, fecha);
        } else if (contexto.casoPsicologia() != null) {
            auditoriaPsicologia.registrar(contexto.casoPsicologia(), actor, accion,
                    "Se registró una acción sobre las remisiones del caso.", fecha);
        } else {
            auditoriaCaso.registrar(contexto.caso(), actor, accion,
                    "Se registró una acción sobre las remisiones del caso.");
        }
    }

    private AtencionAlmaException denegado() {
        return atenciones.sinPermiso("No tiene acceso a este contexto.");
    }
}
