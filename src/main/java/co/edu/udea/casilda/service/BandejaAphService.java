package co.edu.udea.casilda.service;

import co.edu.udea.casilda.exception.AtencionAlmaException;
import co.edu.udea.casilda.model.entity.AtencionAlmaAph;
import co.edu.udea.casilda.model.entity.ReporteCaso;
import co.edu.udea.casilda.model.entity.Usuario;
import co.edu.udea.casilda.repository.AtencionAlmaAphRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

@Service
@RequiredArgsConstructor
@Slf4j
public class BandejaAphService {
    private static final Set<String> CAMPOS = Set.of("origenRemision", "referenciaOrigen", "persona",
            "solicitante", "motivo", "peligroInminente", "consentimiento");
    private static final Map<String, Set<String>> ROLES_ORIGEN = Map.of(
            "EA", Set.of("ADMIN", "EA_COORDINACION", "PROFESIONAL", "COORDINADOR"),
            "SPYB", Set.of("ADMIN", "SPB_ANALISTA"),
            "UAD", Set.of("ADMIN", "UAD_COORDINACION", "UAD_EQUIPO_3", "UAD_EQUIPO_4"));
    /** Origen de las remisiones que llegan solas desde «Reportar caso»; nadie lo puede enviar a mano. */
    public static final String ORIGEN_REPORTE = "REPORTE";
    private static final java.util.regex.Pattern TELEFONO = java.util.regex.Pattern.compile("^[0-9]{7,10}$");
    private static final java.util.regex.Pattern CORREO = java.util.regex.Pattern.compile("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$");
    private static final Set<String> ESTADOS = Set.of("BORRADOR", "EN_GESTION_APH",
            "PENDIENTE_PSICOLOGIA", "ABIERTO_ACTIVO", "EN_SEGUIMIENTO", "CERRADO");

    private final AtencionAlmaService atencionService;
    private final AtencionAlmaAphRepository atenciones;
    private final NamedParameterJdbcTemplate jdbc;
    private final ObjectMapper objectMapper;
    private final LimiteBandejaAphService limiteBandeja;

    @Transactional
    public JsonNode remitir(JsonNode request, Authentication auth) {
        ObjectNode entrada = atencionService.comprobarObjeto(request, "", CAMPOS);
        for (String campo : List.of("origenRemision", "referenciaOrigen", "motivo")) {
            atencionService.validarTipo(entrada, campo, JsonNode::isTextual, "");
        }
        atencionService.validarTipo(entrada, "peligroInminente", JsonNode::isBoolean, "");
        String origen = entrada.path("origenRemision").asText(null);
        if (origen == null || !ROLES_ORIGEN.containsKey(origen)) {
            throw atencionService.validacion(Map.of("origenRemision", "Seleccione un origen válido."));
        }
        atencionService.verificarRol(auth, ROLES_ORIGEN.get(origen));
        String motivo = entrada.path("motivo").asText(null);
        if (!StringUtils.hasText(motivo) || motivo.trim().length() < 10 || motivo.length() > 2000) {
            throw atencionService.validacion(Map.of("motivo", "Ingrese un motivo de 10 a 2000 caracteres."));
        }
        String referencia = entrada.path("referenciaOrigen").asText(null);
        if (referencia != null && referencia.length() > 50) {
            throw atencionService.validacion(Map.of("referenciaOrigen", "Ingrese máximo 50 caracteres."));
        }
        boolean peligro = entrada.path("peligroInminente").asBoolean(false);
        Instant ahora = Instant.now();
        JsonNode consentimiento = entrada.get("consentimiento");
        if (!peligro || (consentimiento != null && !consentimiento.isNull())) {
            atencionService.validarConsentimiento(consentimiento, ahora);
        }
        ObjectNode datos = objectMapper.createObjectNode();
        datos.put("canalIngreso", "REMISION_" + origen);
        datos.set("persona", entrada.path("persona"));
        if (entrada.has("solicitante")) {
            datos.set("solicitante", entrada.get("solicitante"));
        }
        datos.put("motivoConsulta", motivo);
        atencionService.validarTipos(datos);
        atencionService.validarDatos(datos, true);
        JsonNode persona = datos.path("persona");
        if (!persona.path("telefonoPrincipal").isTextual()
                || !StringUtils.hasText(persona.path("telefonoPrincipal").asText())) {
            throw atencionService.validacion(Map.of("persona.telefonoPrincipal", "Indique un teléfono."));
        }

        String tipo = persona.path("tipoIdentificacion").asText();
        String numero = persona.path("numeroIdentificacion").asText().toUpperCase(Locale.ROOT);
        MapSqlParameterSource identidad = new MapSqlParameterSource()
                .addValue("origen", origen).addValue("tipo", tipo).addValue("numero", numero);
        jdbc.queryForObject("""
                SELECT pg_advisory_xact_lock(hashtextextended(
                    'remision-aph:' || :origen || ':' || :tipo || ':' || :numero, 0))
                """, identidad, (rs, row) -> Boolean.TRUE);
        List<String> duplicadas = jdbc.query("""
                SELECT codigo FROM atencionalmaaph
                WHERE datosremision->>'origen' = :origen
                  AND datos->'persona'->>'tipoIdentificacion' = :tipo
                  AND upper(datos->'persona'->>'numeroIdentificacion') = :numero
                  AND estado IN ('PENDIENTE_APH', 'EN_GESTION_APH')
                ORDER BY id LIMIT 1
                """, identidad, (rs, row) -> rs.getString("codigo"));
        if (!duplicadas.isEmpty()) {
            throw new AtencionAlmaException(HttpStatus.CONFLICT, "REMISION_DUPLICADA",
                    "Ya existe una remisión abierta para esta persona y origen.",
                    Map.of("idAtencion", duplicadas.getFirst()));
        }

        ObjectNode evidencia = objectMapper.createObjectNode();
        evidencia.put("origen", origen);
        evidencia.put("peligroInminente", peligro);
        if (referencia != null) {
            evidencia.put("referenciaOrigen", referencia);
        }
        if (consentimiento != null && !consentimiento.isNull()) {
            evidencia.set("consentimiento", consentimiento.deepCopy());
            evidencia.put("fechaRecepcionConsentimiento", ahora.toString());
        }
        Usuario usuario = atencionService.usuario(auth);
        AtencionAlmaAph atencion = new AtencionAlmaAph();
        atencion.setCodigo(atencionService.generarCodigo(ahora));
        atencion.setEstado("PENDIENTE_APH");
        atencion.setVersion(1);
        atencion.setDatos(datos);
        atencion.setDatosRemision(evidencia);
        atencion.setFechaCreacion(ahora);
        atencion.setFechaActualizacion(ahora);
        atenciones.saveAndFlush(atencion);
        atencionService.registrarEvento(atencion, usuario, "CREACION", ahora);
        log.info("Remisión APH {} recibida de {}", atencion.getCodigo(), origen);
        return atencionService.respuesta(atencion, auth);
    }

    /**
     * Remisión que genera un reporte de «Reportar caso» cuya ruta es Línea Alma. Elegir la ruta en el formulario
     * es la autorización de la persona, por eso no lleva el bloque de consentimiento (queda anotado en la evidencia).
     * Sin datos completos, o sin un celular ni un correo válidos, no se remite: el reporte sigue visible en la Bandeja de reparto.
     *
     * @return el código ALMA creado, o vacío si no se pudo o no correspondía remitir
     */
    @Transactional
    public java.util.Optional<String> recibirDeReporte(ReporteCaso reporte) {
        String celular = reporte.getContactoWhatsapp() == null ? null : reporte.getContactoWhatsapp().trim();
        if (celular != null && !TELEFONO.matcher(celular).matches()) {
            celular = null;
        }
        String correo = StringUtils.hasText(reporte.getContactoCorreo()) ? reporte.getContactoCorreo().trim()
                : reporte.getVictimaCorreo() == null ? null : reporte.getVictimaCorreo().trim();
        if (correo != null && (correo.length() > 150 || !CORREO.matcher(correo).matches())) {
            correo = null;
        }
        if (!reporte.tieneDatosCompletos() || (celular == null && correo == null)) {
            log.info("Reporte {} no se remite a Línea Alma: faltan datos de la persona o un medio de contacto válido",
                    reporte.getCodigo());
            return java.util.Optional.empty();
        }
        Instant ahora = Instant.now();
        Long ya = jdbc.queryForObject("""
                SELECT count(*) FROM atencionalmaaph
                WHERE datosremision->>'origen' = :origen AND datosremision->>'referenciaOrigen' = :ref
                """, new MapSqlParameterSource().addValue("origen", ORIGEN_REPORTE)
                        .addValue("ref", reporte.getCodigo()), Long.class);
        if (ya != null && ya > 0) {
            return java.util.Optional.empty();
        }
        ObjectNode datos = objectMapper.createObjectNode();
        datos.put("canalIngreso", "REMISION_" + ORIGEN_REPORTE);
        ObjectNode persona = datos.putObject("persona");
        persona.put("tipoIdentificacion", reporte.getTipoDocumento().getCodigo());
        persona.put("numeroIdentificacion", reporte.getNumeroDocumento().trim());
        persona.put("primerNombre", reporte.getVictimaPrimerNombre());
        if (StringUtils.hasText(reporte.getVictimaSegundoNombre())) {
            persona.put("segundoNombre", reporte.getVictimaSegundoNombre());
        }
        persona.put("primerApellido", reporte.getVictimaPrimerApellido());
        if (StringUtils.hasText(reporte.getVictimaSegundoApellido())) {
            persona.put("segundoApellido", reporte.getVictimaSegundoApellido());
        }
        if (reporte.getFechaNacimiento() != null) {
            persona.put("fechaNacimiento", reporte.getFechaNacimiento().toString());
        }
        if (celular != null) {
            persona.put("telefonoPrincipal", celular);
        }
        if (correo != null) {
            persona.put("correoPersonal", correo);
        }
        String relato = "Reporte " + reporte.getCodigo() + " de «Reportar caso». " + reporte.getDescripcionHechos();
        datos.put("motivoConsulta", relato.length() > 2000 ? relato.substring(0, 2000) : relato);
        atencionService.validarTipos(datos);
        atencionService.validarDatos(datos, true);

        ObjectNode evidencia = objectMapper.createObjectNode();
        evidencia.put("origen", ORIGEN_REPORTE);
        evidencia.put("referenciaOrigen", reporte.getCodigo());
        evidencia.put("peligroInminente", false);
        evidencia.put("consentimientoPorRuta", true);
        evidencia.put("fechaRecepcionConsentimiento", ahora.toString());
        AtencionAlmaAph atencion = new AtencionAlmaAph();
        atencion.setCodigo(atencionService.generarCodigo(ahora));
        atencion.setEstado("PENDIENTE_APH");
        atencion.setVersion(1);
        atencion.setDatos(datos);
        atencion.setDatosRemision(evidencia);
        atencion.setFechaCreacion(ahora);
        atencion.setFechaActualizacion(ahora);
        atenciones.saveAndFlush(atencion);
        if (reporte.getUsuario() != null) {
            atencionService.registrarEvento(atencion, reporte.getUsuario(), "CREACION", ahora);
        }
        reporte.setRemitidoLineaAlma(true);
        log.info("Reporte {} remitido a Línea Alma como {}", reporte.getCodigo(), atencion.getCodigo());
        return java.util.Optional.of(atencion.getCodigo());
    }

    @Transactional
    public JsonNode tomar(String codigo, JsonNode request, Authentication auth) {
        atencionService.verificarRol(auth, RolesAlma.OPERACION_APH);
        ObjectNode datos = atencionService.comprobarObjeto(request, "", Set.of("version"));
        AtencionAlmaAph atencion = atencionService.buscar(codigo, true);
        if (!"PENDIENTE_APH".equals(atencion.getEstado()) || atencion.getTomadaPor() != null) {
            throw new AtencionAlmaException(HttpStatus.CONFLICT, "REMISION_YA_TOMADA",
                    "La remisión ya fue tomada por otra persona.",
                    Map.of("tomadaEn", atencion.getFechaActualizacion().toString()));
        }
        JsonNode version = datos.get("version");
        if (version == null || !version.isIntegralNumber() || !version.canConvertToInt()
                || version.intValue() != atencion.getVersion()) {
            throw new AtencionAlmaException(HttpStatus.CONFLICT, "CONFLICTO_VERSION",
                    "La atención cambió. Recargue antes de continuar.",
                    Map.of("versionActual", atencion.getVersion()));
        }
        Usuario usuario = atencionService.usuario(auth);
        Instant ahora = Instant.now();
        atencion.setTomadaPor(usuario);
        atencion.setEstado("EN_GESTION_APH");
        atencion.setVersion(atencion.getVersion() + 1);
        atencion.setFechaActualizacion(ahora);
        atencionService.registrarEvento(atencion, usuario, "CAMBIO_ESTADO", ahora);
        log.info("Tomada remisión APH {}", codigo);
        return atencionService.respuesta(atencion, auth);
    }

    @Transactional(readOnly = true)
    public Map<String, Object> listar(String vista, String origen, String estado, int page, int size,
                                      Authentication auth) {
        atencionService.verificarRol(auth, RolesAlma.LECTURA_BANDEJA_APH);
        if (!Set.of("remisiones", "mias").contains(vista) || page < 0 || size < 1 || size > 100
                || (origen != null && (!"remisiones".equals(vista) || !(ROLES_ORIGEN.containsKey(origen) || ORIGEN_REPORTE.equals(origen))))
                || (estado != null && (!"mias".equals(vista) || !ESTADOS.contains(estado)))) {
            throw atencionService.validacion(Map.of("filtros", "Seleccione filtros y paginación válidos."));
        }
        limiteBandeja.consumir(atencionService.usuario(auth).getId());
        String filtro = "remisiones".equals(vista)
                ? "a.estado = 'PENDIENTE_APH' AND a.datos->>'canalIngreso' LIKE 'REMISION_%' "
                    + "AND (:origen = '' OR a.datos->>'canalIngreso' = :canal)"
                : "a.estado <> 'PENDIENTE_APH' AND a.idusuariotomador = :usuario "
                    + "AND (:estado = '' OR a.estado = :estado)";
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("origen", origen == null ? "" : origen)
                .addValue("canal", origen == null ? "" : "REMISION_" + origen)
                .addValue("estado", estado == null ? "" : estado)
                .addValue("usuario", atencionService.usuario(auth).getId())
                .addValue("limit", size).addValue("offset", (long) page * size);
        Long total = jdbc.queryForObject("SELECT count(*) FROM atencionalmaaph a WHERE " + filtro, params, Long.class);
        String orden = "remisiones".equals(vista) ? "a.fecha_creacion ASC, a.id ASC"
                : "a.fecha_actualizacion DESC, a.id DESC";
        List<ObjectNode> items = jdbc.query("""
                SELECT a.codigo FROM atencionalmaaph a WHERE
                """ + filtro + " ORDER BY " + orden + " LIMIT :limit OFFSET :offset",
                params, (rs, row) -> {
                    AtencionAlmaAph atencion = atenciones.findByCodigo(rs.getString("codigo")).orElseThrow();
                    ObjectNode salida = atencionService.respuesta(atencion, auth);
                    ObjectNode item = objectMapper.createObjectNode();
                    for (String campo : List.of("idAtencion", "version", "canalIngreso", "origenRemision",
                            "estado", "tomadaPor", "triaje", "sla")) {
                        item.set(campo, salida.path(campo));
                    }
                    ObjectNode persona = item.putObject("persona");
                    JsonNode origenPersona = salida.path("persona");
                    persona.set("tipoIdentificacion", origenPersona.path("tipoIdentificacion"));
                    persona.set("numeroIdentificacion", origenPersona.path("numeroIdentificacion"));
                    persona.put("nombreCompleto", java.util.stream.Stream.of("primerNombre", "segundoNombre",
                                    "primerApellido", "segundoApellido")
                            .map(campo -> origenPersona.path(campo).asText(""))
                            .filter(StringUtils::hasText).collect(java.util.stream.Collectors.joining(" ")));
                    item.set("resumen", salida.path("motivoConsulta"));
                    if (atencion.getDatosRemision() == null) {
                        item.putNull("fechaRemision");
                    } else {
                        item.put("fechaRemision", atencion.getFechaCreacion().toString());
                    }
                    return item;
                });
        return Map.of("items", items, "page", page, "size", size, "total", total);
    }
}
