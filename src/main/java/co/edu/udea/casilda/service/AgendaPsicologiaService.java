package co.edu.udea.casilda.service;

import co.edu.udea.casilda.exception.AtencionAlmaException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;

/** Agenda de controles de Psicología: casos no cerrados con próximo control en el rango pedido. */
@Service
@RequiredArgsConstructor
public class AgendaPsicologiaService {
    private static final ZoneId BOGOTA = ZoneId.of("America/Bogota");
    private static final int DIAS_ADELANTE = 14;
    private static final int MAXIMO_DIAS = 92;

    private final AtencionAlmaService atencionService;
    private final CasoPsicologiaService casos;
    private final NamedParameterJdbcTemplate jdbc;
    private final ObjectMapper objectMapper;

    @Transactional(readOnly = true)
    public List<JsonNode> listar(String desde, String hasta, String alcance, Authentication auth) {
        atencionService.verificarRol(auth, RolesAlma.LECTURA_PSICOLOGIA);
        String alcanceEfectivo = StringUtils.hasText(alcance) ? alcance : "mios";
        if (!"mios".equals(alcanceEfectivo) && !"todos".equals(alcanceEfectivo)) {
            throw new AtencionAlmaException(HttpStatus.BAD_REQUEST, "VALIDACION", "Revise los filtros.",
                    Map.of("alcance", "Use mios o todos."));
        }
        // Los días son locales de Bogotá y el día «hasta» entra completo.
        LocalDate hoy = LocalDate.now(BOGOTA);
        LocalDate inicio;
        LocalDate fin;
        try {
            inicio = StringUtils.hasText(desde) ? LocalDate.parse(desde) : hoy.minusDays(1);
            fin = StringUtils.hasText(hasta) ? LocalDate.parse(hasta) : hoy.plusDays(DIAS_ADELANTE);
        } catch (DateTimeParseException ex) {
            throw rangoInvalido();
        }
        if (fin.isBefore(inicio) || ChronoUnit.DAYS.between(inicio, fin) > MAXIMO_DIAS) {
            throw rangoInvalido();
        }
        MapSqlParameterSource parametros = new MapSqlParameterSource()
                .addValue("desde", OffsetDateTime.ofInstant(inicio.atStartOfDay(BOGOTA).toInstant(), ZoneOffset.UTC))
                .addValue("hasta", OffsetDateTime.ofInstant(
                        fin.plusDays(1).atStartOfDay(BOGOTA).toInstant(), ZoneOffset.UTC))
                .addValue("todos", "todos".equals(alcanceEfectivo))
                .addValue("usuario", atencionService.usuario(auth).getId());
        return jdbc.query("""
                SELECT c.codigo, c.proximocontrol, u.nombre AS profesional,
                       (SELECT count(*) FROM seguimientocasopsicologia s
                        WHERE s.idcasopsicologia = c.id) AS seguimientos,
                       persona.nombre AS nombre_completo,
                       ultimo.recordatorioestado, ultimo.recordatoriocorreo, ultimo.recordatoriofechaenvio
                FROM casopsicologia c
                JOIN usuario u ON u.id = c.idprofesional
                LEFT JOIN LATERAL (
                    SELECT concat_ws(' ', NULLIF(a.datos->'persona'->>'primerNombre', ''),
                               NULLIF(a.datos->'persona'->>'segundoNombre', ''),
                               NULLIF(a.datos->'persona'->>'primerApellido', ''),
                               NULLIF(a.datos->'persona'->>'segundoApellido', '')) AS nombre
                    FROM atencionalmaaph a
                    WHERE a.id IN (
                        SELECT pc.idatencion FROM primercontactopsicologia pc WHERE pc.idcasopsicologia = c.id
                        UNION
                        SELECT r.idatencion FROM resolucionrecontactopsicologia r WHERE r.idcasopsicologia = c.id)
                    ORDER BY a.fecha_actualizacion DESC, a.id DESC
                    LIMIT 1
                ) persona ON true
                LEFT JOIN LATERAL (
                    SELECT s.recordatorioestado, s.recordatoriocorreo, s.recordatoriofechaenvio
                    FROM seguimientocasopsicologia s
                    WHERE s.idcasopsicologia = c.id
                    ORDER BY s.numero DESC
                    LIMIT 1
                ) ultimo ON true
                WHERE c.estado <> 'CERRADO'
                  AND c.proximocontrol >= :desde AND c.proximocontrol < :hasta
                  AND (:todos OR c.idprofesional = :usuario)
                ORDER BY c.proximocontrol, c.codigo
                """, parametros, (rs, row) -> {
            ObjectNode item = objectMapper.createObjectNode();
            item.put("numeroCaso", rs.getString("codigo"));
            item.put("nombreCompleto", rs.getString("nombre_completo") == null ? "" : rs.getString("nombre_completo"));
            item.put("proximoControl", rs.getTimestamp("proximocontrol").toInstant().toString());
            item.put("numeroSeguimientos", rs.getLong("seguimientos"));
            item.put("profesional", rs.getString("profesional"));
            Timestamp envio = rs.getTimestamp("recordatoriofechaenvio");
            item.set("recordatorio", casos.recordatorio(rs.getString("recordatorioestado"),
                    rs.getString("recordatoriocorreo"), envio == null ? null : envio.toInstant()));
            return (JsonNode) item;
        });
    }

    private AtencionAlmaException rangoInvalido() {
        return new AtencionAlmaException(HttpStatus.BAD_REQUEST, "VALIDACION", "Revise los filtros.",
                Map.of("desde", "El rango de fechas no es válido."));
    }
}
