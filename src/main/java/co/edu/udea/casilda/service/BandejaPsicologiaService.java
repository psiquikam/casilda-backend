package co.edu.udea.casilda.service;

import co.edu.udea.casilda.dto.response.BandejaPsicologiaResponse;
import co.edu.udea.casilda.exception.AtencionAlmaException;
import co.edu.udea.casilda.model.entity.AtencionAlmaAph;
import co.edu.udea.casilda.model.entity.Usuario;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class BandejaPsicologiaService {
    /**
     * Filas de la bandeja con las mismas columnas para cualquier origen. Hoy solo hay novedades; los
     * controles programados (bandera seguimientosEnBandeja) se suman aquí con UNION ALL.
     */
    private static final String NOVEDADES = """
            SELECT 'NOVEDAD' AS tipo_fila, a.codigo AS codigo, a.codigo AS id_atencion, a.version AS version,
                   a.estado AS estado, a.triaje AS triaje, a.fechaderivacion AS fecha_derivacion,
                   a.datos->>'canalIngreso' AS canal,
                   a.datos->'cierre'->>'motivo' AS motivo_cierre,
                   a.datos->'persona'->>'tipoIdentificacion' AS tipo_documento,
                   a.datos->'persona'->>'numeroIdentificacion' AS documento,
                   concat_ws(' ', a.datos->'persona'->>'primerNombre',
                       a.datos->'persona'->>'segundoNombre', a.datos->'persona'->>'primerApellido',
                       a.datos->'persona'->>'segundoApellido') AS nombre,
                   psicologia.nombre AS tomada_por,
                   psicologia.email AS tomada_por_email,
                   (SELECT count(*) FROM intentocontactopsicologia i
                    WHERE i.idatencionalmaaph = a.id) AS intentos_realizados,
                   (a.estado = 'PENDIENTE_PSICOLOGIA' AND
            """ + CasosActivosPsicologiaService.EXISTE_PARA_ATENCION + """
                   ) AS recontacto,
                   (CASE a.triaje WHEN 'ALTO' THEN 12 WHEN 'MEDIO' THEN 24 ELSE 48 END) AS horas_limite,
                   a.fechaderivacion +
                     (CASE a.triaje WHEN 'ALTO' THEN 12 WHEN 'MEDIO' THEN 24 ELSE 48 END) * interval '1 hour' AS vence,
                   CAST(NULL AS integer) AS numero_control,
                   CASE WHEN a.datos->'psicologia'->'contactoEfectivo'->>'inicioAtencion' = 'CONCERTADA'
                             AND coalesce(a.datos->'psicologia'->>'atencionIniciada', 'false') <> 'true'
                        THEN a.datos->'psicologia'->'contactoEfectivo'->>'fechaConcertada' END
                       AS atencion_concertada,
                   CAST(NULL AS timestamptz) AS proximo_control
            FROM atencionalmaaph a
            LEFT JOIN usuario psicologia ON psicologia.id = a.idusuariotomadorpsicologia
            WHERE a.fechaderivacion IS NOT NULL
              AND (a.estado = 'PENDIENTE_PSICOLOGIA'
                   OR (a.estado = 'CERRADO' AND a.datos->'cierre'->>'motivo' = 'NO_CONTACTO'
                       AND a.datos->'cierre'->>'numeroCaso' IS NULL))
            """;

    /**
     * Controles programados de los casos activos (bandera seguimientosEnBandeja), con las mismas
     * columnas de NOVEDADES. El código de la fila es el número del caso; canal y triaje salen del
     * caso y de su primera atención, con los mismos valores por defecto del servidor simulado.
     */
    private static final String CONTROLES = """
            SELECT 'SEGUIMIENTO', c.codigo, c.codigo, c.version, 'EN_SEGUIMIENTO',
                   coalesce(c.triajeaph, 'ALTO'), c.fechaapertura,
                   coalesce((SELECT a.datos->>'canalIngreso' FROM primercontactopsicologia pc
                             JOIN atencionalmaaph a ON a.id = pc.idatencion
                             WHERE pc.idcasopsicologia = c.id ORDER BY pc.fecharegistro, pc.id LIMIT 1), 'LLAMADA'),
                   CAST(NULL AS text), ti.codigo, c.numerodocumento,
                   concat_ws(' ', p.primernombre, p.segundonombre, p.primerapellido, p.segundoapellido),
                   profesional.nombre, profesional.email, 0, false, 0, c.proximocontrol,
                   (SELECT count(*) FROM seguimientocasopsicologia s WHERE s.idcasopsicologia = c.id) + 2,
                   CAST(NULL AS text), c.proximocontrol
            FROM casopsicologia c
            JOIN tipoidentificacion ti ON ti.id = c.idtipoidentificacion
            LEFT JOIN persona p ON p.id = c.idpersona
            LEFT JOIN usuario profesional ON profesional.id = c.idprofesional
            WHERE c.estado IN ('ABIERTO', 'ACTIVO', 'EN_CIERRE') AND c.proximocontrol IS NOT NULL
            """;

    /**
     * Sin «estado» van pendientes y cerradas juntas (opción «Todos» de la pantalla). Los controles
     * son trabajo pendiente: salen sin filtro de estado o con PENDIENTE_PSICOLOGIA, y nunca con semáforo.
     */
    private static final String FILTROS = """
            FROM filas f
            WHERE (:estado = '' OR f.estado = :estado
                   OR (f.tipo_fila = 'SEGUIMIENTO' AND :estado = 'PENDIENTE_PSICOLOGIA'))
              AND (:tipo = '' OR f.tipo_fila = :tipo)
              AND (:triaje = '' OR f.triaje = :triaje)
              AND (:documento = '' OR strpos(f.documento, :documento) > 0)
              AND (:semaforo = '' OR (f.tipo_fila = 'NOVEDAD' AND
                   CASE
                     WHEN extract(epoch FROM (f.vence - CAST(:ahora AS timestamptz))) < f.horas_limite * 720
                       THEN 'ROJO'
                     WHEN extract(epoch FROM (f.vence - CAST(:ahora AS timestamptz))) <= f.horas_limite * 1800
                       THEN 'AMARILLO'
                     ELSE 'VERDE'
                   END = :semaforo))
            """;

    /** Texto comparable sin distinguir mayúsculas ni tildes; la ñ queda después de la n. */
    private static String textoOrden(String columna) {
        return "replace(translate(lower(coalesce(" + columna + ", '')), 'áéíóúü', 'aeiouu'), 'ñ', 'n~') COLLATE \"C\"";
    }

    /**
     * Orden por defecto (BE-PR-01): en plazo, del más próximo a vencer al menos próximo; después lo
     * vencido, del que venció hace menos al que venció hace más; al final lo cerrado.
     */
    private static final String ORDEN_POR_DEFECTO = """
            CASE WHEN f.tipo_fila = 'NOVEDAD' AND f.estado <> 'PENDIENTE_PSICOLOGIA' THEN 2
                 WHEN f.vence > CAST(:ahora AS timestamptz) THEN 0 ELSE 1 END,
            CASE WHEN (f.tipo_fila <> 'NOVEDAD' OR f.estado = 'PENDIENTE_PSICOLOGIA')
                      AND f.vence <= CAST(:ahora AS timestamptz)
                 THEN -extract(epoch FROM f.vence) ELSE extract(epoch FROM f.vence) END,
            f.codigo COLLATE "C"
            """;

    /**
     * Qué compara cada columna de «sort». Es lo mismo que la persona lee en la celda
     * (casilda-frontend: psicologia/dominio/orden-columna-bandeja.ts). Canal y estado se ordenan por su
     * etiqueta en español; los rangos siguen el orden alfabético de esas etiquetas.
     */
    private static final Map<String, List<String>> COLUMNAS_ORDEN = Map.of(
            "codigo", List.of("f.codigo COLLATE \"C\""),
            "tipo", List.of("CASE WHEN f.tipo_fila = 'SEGUIMIENTO' THEN 1 ELSE 0 END",
                    "coalesce(f.numero_control, 0)"),
            "persona", List.of(textoOrden("f.nombre")),
            "triaje", List.of("CASE f.triaje WHEN 'BAJO' THEN 0 WHEN 'MEDIO' THEN 1 WHEN 'ALTO' THEN 2 ELSE 3 END"),
            "canal", List.of("""
                    CASE WHEN f.tipo_fila = 'SEGUIMIENTO' THEN 0 ELSE CASE f.canal
                         WHEN 'REMISION_UAD' THEN 1 WHEN 'REMISION_SPYB' THEN 2 WHEN 'REMISION_EA' THEN 3
                         WHEN 'LLAMADA' THEN 4 WHEN 'WHATSAPP' THEN 5 ELSE 6 END END"""),
            "derivada", List.of("f.fecha_derivacion"),
            "plazo", List.of("f.vence"),
            "estado", List.of("""
                    CASE WHEN f.tipo_fila = 'SEGUIMIENTO' THEN 1 WHEN f.estado = 'CERRADO' THEN 0
                         WHEN f.estado = 'PENDIENTE_PSICOLOGIA' THEN 2 ELSE 3 END"""),
            "aCargo", List.of(textoOrden("f.tomada_por")));

    private final NamedParameterJdbcTemplate jdbc;
    private final AtencionAlmaService atencionService;
    private final NovedadPsicologiaService novedadService;
    private final ReglasFase3Alma reglas;

    @Transactional(readOnly = true)
    public BandejaPsicologiaResponse listar(String estado, String triaje, String semaforo,
                                             String documento, String tipo, String sort, int page, int size,
                                             Authentication auth) {
        atencionService.verificarRol(auth, RolesAlma.LECTURA_PSICOLOGIA);
        validar("estado", estado, Set.of("PENDIENTE_PSICOLOGIA", "CERRADO"));
        // Sin los controles en la bandeja el filtro «tipo» no existe.
        validar("tipo", tipo, reglas.isSeguimientosEnBandeja() ? Set.of("NOVEDAD", "SEGUIMIENTO") : Set.of());
        validar("triaje", triaje, Set.of("ALTO", "MEDIO", "BAJO"));
        validar("semaforo", semaforo, Set.of("VERDE", "AMARILLO", "ROJO"));
        String orden = orden(sort);
        if (page < 0 || size < 1 || size > 100) {
            throw error(Map.of("page", "Use una página válida y un tamaño entre 1 y 100."));
        }
        Instant ahora = Instant.now();
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("estado", estado == null ? "" : estado)
                .addValue("tipo", tipo == null ? "" : tipo)
                .addValue("triaje", triaje == null ? "" : triaje)
                .addValue("semaforo", semaforo == null ? "" : semaforo)
                .addValue("documento", documento == null ? "" : documento)
                .addValue("ahora", java.time.OffsetDateTime.ofInstant(ahora, java.time.ZoneOffset.UTC))
                .addValue("limit", size).addValue("offset", (long) page * size);
        String filas = "WITH filas AS (" + NOVEDADES
                + (reglas.isSeguimientosEnBandeja() ? " UNION ALL " + CONTROLES : "") + ") ";
        Long total = jdbc.queryForObject(filas + "SELECT count(*) " + FILTROS, params, Long.class);
        // El orden va antes de paginar: es de toda la bandeja, no de la página.
        String sql = filas + "SELECT f.* " + FILTROS + " ORDER BY " + orden + " LIMIT :limit OFFSET :offset";
        List<BandejaPsicologiaResponse.Item> items = jdbc.query(sql, params, (rs, row) -> {
            Instant fecha = rs.getTimestamp("fecha_derivacion").toInstant();
            String nivel = rs.getString("triaje");
            boolean control = "SEGUIMIENTO".equals(rs.getString("tipo_fila"));
            if (control) {
                // El plazo de un control es su fecha programada; no tiene semáforo de primer contacto.
                Instant proximo = rs.getTimestamp("proximo_control").toInstant();
                return new BandejaPsicologiaResponse.Item(rs.getString("id_atencion"), rs.getInt("version"),
                        new BandejaPsicologiaResponse.Persona(rs.getString("tipo_documento"),
                                rs.getString("documento"), rs.getString("nombre").trim()),
                        nivel, rs.getString("canal"), rs.getString("estado"), fecha, rs.getString("tomada_por"),
                        auth != null && auth.getName().equalsIgnoreCase(rs.getString("tomada_por_email")),
                        false, 0, Map.of("horasLimite", 0, "venceEn", proximo, "ahoraServidor", ahora), null,
                        "SEGUIMIENTO", new BandejaPsicologiaResponse.Control(rs.getString("codigo"),
                                rs.getInt("numero_control"), proximo), null);
            }
            return new BandejaPsicologiaResponse.Item(rs.getString("id_atencion"), rs.getInt("version"),
                    new BandejaPsicologiaResponse.Persona(rs.getString("tipo_documento"), rs.getString("documento"),
                            rs.getString("nombre").trim()), nivel, rs.getString("canal"), rs.getString("estado"),
                            fecha, rs.getString("tomada_por"),
                            auth != null && auth.getName().equalsIgnoreCase(rs.getString("tomada_por_email")),
                            rs.getBoolean("recontacto"), rs.getInt("intentos_realizados"),
                            SlaPsicologia.calcular(nivel, fecha, ahora),
                            "CERRADO".equals(rs.getString("estado")) ? rs.getString("motivo_cierre") : null,
                            "NOVEDAD", null, rs.getString("atencion_concertada"));
        });
        return new BandejaPsicologiaResponse(items, page, size, Objects.requireNonNull(total),
                novedadService.maximoIntentos());
    }

    @Transactional
    public JsonNode tomar(String idAtencion, JsonNode request, Authentication auth) {
        atencionService.verificarRol(auth, RolesAlma.ESCRITURA_PSICOLOGIA);
        ObjectNode cuerpo = atencionService.comprobarObjeto(request, "", Set.of("version"));
        validarVersionFormato(cuerpo.get("version"));
        AtencionAlmaAph atencion = atencionService.buscar(idAtencion, true);
        verificarNovedadPsicologia(atencion);
        if (!"PENDIENTE_PSICOLOGIA".equals(atencion.getEstado())) {
            throw novedadCerrada();
        }

        Usuario actor = atencionService.usuario(auth);
        if (atencion.getTomadaPorPsicologia() != null) {
            if (atencion.getTomadaPorPsicologia().getId().equals(actor.getId())) {
                return respuestaPsicologia(atencion, auth);
            }
            throw new AtencionAlmaException(HttpStatus.CONFLICT, "NOVEDAD_YA_TOMADA",
                            "Otra profesional ya tomó esta novedad.",
                            Map.of("tomadaPor", atencion.getTomadaPorPsicologia().getNombre(),
                                    "tomadaEn", atencion.getFechaTomaPsicologia() == null
                                            ? "" : atencion.getFechaTomaPsicologia().toString()));
        }
        validarVersion(atencion, cuerpo.get("version"));

        Instant ahora = Instant.now();
        atencion.setTomadaPorPsicologia(actor);
        atencion.setFechaTomaPsicologia(ahora);
        atencion.setVersion(atencion.getVersion() + 1);
        atencion.setFechaActualizacion(ahora);
        atencionService.registrarEvento(atencion, actor, "TOMA_PSICOLOGIA", ahora);
        return respuestaPsicologia(atencion, auth);
    }

    @Transactional
    public JsonNode liberar(String idAtencion, JsonNode request, Authentication auth) {
        atencionService.verificarRol(auth, RolesAlma.ESCRITURA_PSICOLOGIA);
        ObjectNode cuerpo = atencionService.comprobarObjeto(request, "", Set.of("version"));
        AtencionAlmaAph atencion = atencionService.buscar(idAtencion, true);
        verificarNovedadPsicologia(atencion);
        if (!"PENDIENTE_PSICOLOGIA".equals(atencion.getEstado())) {
            throw novedadCerrada();
        }
        Usuario actor = atencionService.usuario(auth);
        // ADMIN puede liberar una novedad que tomó otra persona, para retomarla.
        if (atencion.getTomadaPorPsicologia() == null
                || (!RolesAlma.tiene(auth, RolesAlma.ADMIN)
                        && !atencion.getTomadaPorPsicologia().getId().equals(actor.getId()))) {
            throw new AtencionAlmaException(HttpStatus.UNPROCESSABLE_ENTITY, "NOVEDAD_NO_TOMADA",
                            "Solo quien tomó la novedad puede liberarla.",
                            Map.of("tomadaPor", atencion.getTomadaPorPsicologia() == null
                                    ? "" : atencion.getTomadaPorPsicologia().getNombre()));
        }
        validarVersion(atencion, cuerpo.get("version"));

        Instant ahora = Instant.now();
        atencion.setTomadaPorPsicologia(null);
        atencion.setFechaTomaPsicologia(null);
        atencion.setVersion(atencion.getVersion() + 1);
        atencion.setFechaActualizacion(ahora);
        atencionService.registrarEvento(atencion, actor, "LIBERACION_PSICOLOGIA", ahora);
        return respuestaPsicologia(atencion, auth);
    }

    private JsonNode respuestaPsicologia(AtencionAlmaAph atencion, Authentication auth) {
        return novedadService.respuestaPsicologia(atencion, auth);
    }

    private void verificarNovedadPsicologia(AtencionAlmaAph atencion) {
        if (atencion.getFechaDerivacion() == null) {
            throw new AtencionAlmaException(HttpStatus.NOT_FOUND, "NOVEDAD_NO_ENCONTRADA",
                            "No se encontró una novedad derivada a Psicología.", Map.of());
        }
    }

    private void validarVersion(AtencionAlmaAph atencion, JsonNode version) {
        validarVersionFormato(version);
        if (version.intValue() != atencion.getVersion()) {
            throw new AtencionAlmaException(HttpStatus.CONFLICT, "CONFLICTO_VERSION",
                            "La novedad cambió. Recargue antes de continuar.",
                            Map.of("versionActual", atencion.getVersion()));
        }
    }

    private void validarVersionFormato(JsonNode version) {
        if (version == null || !version.isIntegralNumber() || !version.canConvertToInt()) {
            throw new AtencionAlmaException(HttpStatus.CONFLICT, "CONFLICTO_VERSION",
                            "Indique la versión actual de la novedad.", Map.of());
        }
    }

    private AtencionAlmaException novedadCerrada() {
        return new AtencionAlmaException(HttpStatus.UNPROCESSABLE_ENTITY, "NOVEDAD_CERRADA",
                "La novedad ya no está pendiente.", Map.of());
    }

    /**
     * Traduce «sort=columna,direccion» a un ORDER BY. Sin «sort» rige el orden por defecto. El
     * desempate es siempre por código ascendente, para que el orden sea estable entre páginas.
     * Solo se concatenan expresiones fijas de COLUMNAS_ORDEN, nunca el texto recibido.
     */
    private String orden(String sort) {
        if (sort == null || sort.isEmpty()) {
            return ORDEN_POR_DEFECTO;
        }
        String[] partes = sort.split(",", -1);
        String direccion = partes.length > 1 ? partes[1] : "asc";
        List<String> expresiones = COLUMNAS_ORDEN.get(partes[0]);
        if (partes.length > 2 || expresiones == null || !Set.of("asc", "desc").contains(direccion)) {
            throw error(Map.of("sort", "El orden pedido no es válido."));
        }
        StringBuilder orden = new StringBuilder();
        for (String expresion : expresiones) {
            orden.append(expresion).append("asc".equals(direccion) ? " ASC" : " DESC").append(", ");
        }
        return orden.append("f.codigo COLLATE \"C\" ASC").toString();
    }

    private void validar(String campo, String valor, Set<String> valores) {
        if (valor != null && !valor.isEmpty() && !valores.contains(valor)) {
            throw error(Map.of(campo, "Seleccione un valor válido."));
        }
    }

    private AtencionAlmaException error(Map<String, String> detalles) {
        return new AtencionAlmaException(HttpStatus.BAD_REQUEST, "VALIDACION", "Revise los filtros.", detalles);
    }
}
