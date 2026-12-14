package co.edu.udea.casilda.service;

import co.edu.udea.casilda.dto.response.IntentoContactoPsicologiaResponse;
import co.edu.udea.casilda.dto.response.NotificacionesPsicologiaResponse;
import co.edu.udea.casilda.exception.AtencionAlmaException;
import co.edu.udea.casilda.model.entity.AtencionAlmaAph;
import co.edu.udea.casilda.model.entity.IntentoContactoPsicologia;
import co.edu.udea.casilda.model.entity.Usuario;
import co.edu.udea.casilda.repository.CatalogoAlmaItemRepository;
import co.edu.udea.casilda.repository.IntentoContactoPsicologiaRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import jakarta.validation.Validator;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
@RequiredArgsConstructor
@Slf4j
public class NovedadPsicologiaService {
    private static final Set<String> ROLES_LECTURA = RolesAlma.LECTURA_PSICOLOGIA;
    private static final Set<String> ROLES_ESCRITURA = RolesAlma.ESCRITURA_PSICOLOGIA;
    private static final int MIN_NOTA = 5;
    private static final int MIN_JUSTIFICACION = 10;
    /** Resultado fijo, fuera del catálogo «resultados-intento»: la persona contestó. */
    static final String CONTACTO_EFECTIVO = "CONTACTO_EFECTIVO";
    private static final Set<String> CAMPOS_PERSONA_EDITABLES = Set.of(
            "fechaNacimiento", "identidadGenero", "vinculoUniversidad",
            "telefonoPrincipal", "correoPersonal", "correoInstitucional", "ciudad", "estrato");
    private static final Set<String> CAMPOS_PERSONA_IGNORADOS = Set.of(
            "nombres", "apellidos", "primerNombre", "segundoNombre",
            "primerApellido", "segundoApellido", "tipoIdentificacion", "numeroIdentificacion");
    private static final Set<String> CAMPOS_PERSONA_PATCH = union(
            CAMPOS_PERSONA_EDITABLES, CAMPOS_PERSONA_IGNORADOS);

    private final AtencionAlmaService atencionService;
    private final IntentoContactoPsicologiaRepository intentos;
    private final CatalogoAlmaItemRepository catalogos;
    private final ObjectMapper objectMapper;
    private final NamedParameterJdbcTemplate jdbc;
    private final CasosActivosPsicologiaService casosActivos;
    private final Validator validator;
    private final ValidacionVioletaAlma violeta;
    private final co.edu.udea.casilda.repository.CreacionCasoPsicologiaRepository creacion;

    /** Resultado de reservar el número del caso: «creada» distingue la primera vez de la repetición. */
    public record ReservaCaso(String numeroCaso, boolean creada) {}

    /** Tope del protocolo de intentos (RN-ALMA-03). Lo validó producto en 5; se puede ajustar por despliegue. */
    @Value("${app.alma.psicologia.max-intentos:5}")
    private int maxIntentos;

    int maximoIntentos() {
        return maxIntentos;
    }

    @Transactional(readOnly = true)
    public NotificacionesPsicologiaResponse notificaciones(Authentication auth) {
        atencionService.verificarRol(auth, ROLES_LECTURA);
        Instant ahora = Instant.now();
        String sql = """
                SELECT count(*) AS pendientes,
                       count(*) FILTER (WHERE
                """ + CasosActivosPsicologiaService.EXISTE_PARA_ATENCION + """
                       ) AS recontactos,
                       count(*) FILTER (WHERE a.fechaderivacion +
                           (CASE a.triaje WHEN 'ALTO' THEN 12 WHEN 'MEDIO' THEN 24 ELSE 48 END)
                           * interval '1 hour' <= CAST(:ahora AS timestamptz)) AS vencidos
                FROM atencionalmaaph a
                WHERE a.estado = 'PENDIENTE_PSICOLOGIA' AND a.fechaderivacion IS NOT NULL
                """;
        return jdbc.queryForObject(sql,
                new MapSqlParameterSource("ahora", OffsetDateTime.ofInstant(ahora, java.time.ZoneOffset.UTC)),
                (rs, row) -> new NotificacionesPsicologiaResponse(
                        rs.getLong("pendientes"), rs.getLong("recontactos"), rs.getLong("vencidos"), ahora));
    }

    @Transactional(readOnly = true)
    public JsonNode obtener(String idAtencion, Authentication auth) {
        atencionService.verificarRol(auth, ROLES_LECTURA);
        AtencionAlmaAph atencion = buscarNovedad(idAtencion, false);
        return respuestaPsicologia(atencion, auth);
    }

    @Transactional
    public JsonNode actualizarPersona(String idAtencion, JsonNode request, Authentication auth) {
        atencionService.verificarRol(auth, ROLES_ESCRITURA);
        ObjectNode cuerpo = atencionService.comprobarObjeto(request, "", Set.of("version", "persona"));
        JsonNode personaNodo = cuerpo.get("persona");
        if (!(personaNodo instanceof ObjectNode persona)) {
            throw atencionService.validacion(Map.of("persona", "Se esperaba un objeto."));
        }
        atencionService.comprobarObjeto(persona, "persona",
                union(CAMPOS_PERSONA_PATCH, ValidacionVioletaAlma.PERSONA_AMPLIADA));
        if (union(CAMPOS_PERSONA_EDITABLES, ValidacionVioletaAlma.PERSONA_AMPLIADA).stream()
                .noneMatch(persona::has)) {
            throw atencionService.validacion(Map.of("persona", "Incluya al menos un campo editable."));
        }

        AtencionAlmaAph atencion = buscarNovedad(idAtencion, true);
        Usuario actor = atencionService.usuario(auth);
        verificarGestion(atencion, cuerpo.get("version"), actor);
        Map<String, String> errores = validarPersona(persona);
        // Caracterización ampliada: es de Psicología y se guarda aparte de la persona que lee APH.
        ObjectNode cambiosAmpliada = ValidacionVioletaAlma.separarAmpliada(persona.deepCopy());
        ObjectNode ampliada = ValidacionVioletaAlma.ampliadaGuardada(atencion.getDatos());
        String vinculo = persona.hasNonNull("vinculoUniversidad") ? persona.path("vinculoUniversidad").asText()
                : atencion.getDatos().path("persona").path("vinculoUniversidad").asText(null);
        violeta.validarAmpliada(cambiosAmpliada, ampliada, vinculo, "persona.", errores);
        if (!errores.isEmpty()) {
            throw new AtencionAlmaException(HttpStatus.BAD_REQUEST, "VALIDACION",
                    "Revise los datos de la persona.", errores);
        }

        ObjectNode datos = ((ObjectNode) atencion.getDatos()).deepCopy();
        if (!cambiosAmpliada.isEmpty()) {
            ampliada.setAll(cambiosAmpliada);
            ValidacionVioletaAlma.psicologia(datos).set("persona", ampliada);
        }
        JsonNode actual = datos.path("persona");
        ObjectNode personaActualizada = actual instanceof ObjectNode objeto
                ? objeto.deepCopy() : objectMapper.createObjectNode();
        CAMPOS_PERSONA_EDITABLES.stream().filter(persona::has)
                .forEach(campo -> personaActualizada.set(campo, persona.get(campo).deepCopy()));
        datos.set("persona", personaActualizada);
        atencion.setDatos(datos);
        atencion.setVersion(atencion.getVersion() + 1);
        Instant ahora = Instant.now();
        atencion.setFechaActualizacion(ahora);
        atencionService.registrarEvento(atencion, actor, "ACTUALIZACION_PERSONA", ahora);
        log.info("Actualizados datos de la persona en novedad de Psicología {}", idAtencion);
        return respuestaPsicologia(atencion, auth);
    }

    @Transactional(readOnly = true)
    public List<IntentoContactoPsicologiaResponse> listarIntentos(String idAtencion, Authentication auth) {
        atencionService.verificarRol(auth, ROLES_LECTURA);
        AtencionAlmaAph atencion = buscarNovedad(idAtencion, false);
        return intentos.findByAtencion_IdOrderByNumeroAsc(atencion.getId()).stream()
                .map(this::respuestaIntento)
                .toList();
    }

    @Transactional
    public JsonNode registrarIntento(String idAtencion, JsonNode request, Authentication auth) {
        atencionService.verificarRol(auth, ROLES_ESCRITURA);
        ObjectNode cuerpo = atencionService.comprobarObjeto(request, "",
                Set.of("version", "fechaHora", "resultado", "nota", "justificacion",
                        "inicioAtencion", "fechaConcertada"));
        AtencionAlmaAph atencion = buscarNovedad(idAtencion, true);
        Usuario actor = atencionService.usuario(auth);
        verificarGestion(atencion, cuerpo.get("version"), actor);

        List<IntentoContactoPsicologia> historial = intentos.findByAtencion_IdOrderByNumeroAsc(atencion.getId());
        int numero = historial.size() + 1;
        if (numero > maxIntentos) {
            throw new AtencionAlmaException(HttpStatus.UNPROCESSABLE_ENTITY, "INTENTOS_AGOTADOS",
                    "Ya se registraron todos los intentos del protocolo.",
                    Map.of("intentos", historial.size(), "maximo", maxIntentos));
        }

        Map<String, String> errores = validarIntento(cuerpo, numero);
        if (!errores.isEmpty()) {
            throw new AtencionAlmaException(HttpStatus.BAD_REQUEST, "VALIDACION",
                    "Revise los datos del intento de contacto.", errores);
        }

        Instant ahora = Instant.now();
        Instant fechaHora = OffsetDateTime.parse(cuerpo.path("fechaHora").asText()).toInstant();
        String justificacion = cuerpo.path("justificacion").asText(null);
        IntentoContactoPsicologia intento = new IntentoContactoPsicologia();
        intento.setAtencion(atencion);
        intento.setNumero(numero);
        intento.setProtocolo(protocolo(numero));
        intento.setFechaHora(fechaHora);
        intento.setResultado(cuerpo.path("resultado").asText());
        intento.setNota(cuerpo.path("nota").asText().trim());
        intento.setJustificacion(StringUtils.hasText(justificacion) ? justificacion.trim() : null);
        intento.setAutor(actor);
        intentos.saveAndFlush(intento);

        if (CONTACTO_EFECTIVO.equals(intento.getResultado())) {
            // Ocupa número de intento, pero nunca cierra la novedad: deja constancia de cómo inicia la atención.
            String inicio = cuerpo.path("inicioAtencion").asText();
            ObjectNode datos = ((ObjectNode) atencion.getDatos()).deepCopy();
            ObjectNode psicologia = ValidacionVioletaAlma.psicologia(datos);
            ObjectNode contacto = psicologia.putObject("contactoEfectivo");
            contacto.put("fechaHora", fechaHora.toString());
            contacto.put("inicioAtencion", inicio);
            contacto.put("fechaConcertada", "CONCERTADA".equals(inicio)
                    ? OffsetDateTime.parse(cuerpo.path("fechaConcertada").asText()).toInstant().toString() : null);
            contacto.put("autor", actor.getNombre());
            if ("AHORA".equals(inicio)) {
                psicologia.put("atencionIniciada", true);
            }
            atencion.setDatos(datos);
        }
        if (numero == maxIntentos && !"CONTACTO_EFECTIVO".equals(intento.getResultado())) {
            ObjectNode datos = ((ObjectNode) atencion.getDatos()).deepCopy();
            ObjectNode cierre = datos.putObject("cierre");
            cierre.put("motivo", "NO_CONTACTO");
            cierre.put("observacion", "Cierre automático: se agotaron los intentos de contacto.");
            cierre.put("fecha", ahora.toString());
            atencion.setDatos(datos);
            atencion.setEstado("CERRADO");
        }
        atencion.setVersion(atencion.getVersion() + 1);
        atencion.setFechaActualizacion(ahora);
        atencionService.registrarEvento(atencion, actor,
                "CERRADO".equals(atencion.getEstado()) ? "CAMBIO_ESTADO" : "INTENTO_PSICOLOGIA", ahora);
        log.info("Registrado intento {}/{} para novedad {}", numero, maxIntentos, idAtencion);
        return respuestaPsicologia(atencion, auth);
    }

    /** Inicia la atención después de un contacto efectivo concertado. Repetirlo no cambia nada. */
    @Transactional
    public JsonNode iniciarAtencion(String idAtencion, JsonNode request, Authentication auth) {
        atencionService.verificarRol(auth, ROLES_ESCRITURA);
        ObjectNode cuerpo = atencionService.comprobarObjeto(request, "", Set.of("version"));
        AtencionAlmaAph atencion = buscarNovedad(idAtencion, true);
        Usuario actor = atencionService.usuario(auth);
        JsonNode psicologia = atencion.getDatos().path("psicologia");
        boolean iniciada = psicologia.path("atencionIniciada").asBoolean(false);
        // Con la atención ya iniciada no se exige versión: la respuesta es la novedad tal como está.
        verificarGestion(atencion, iniciada ? com.fasterxml.jackson.databind.node.IntNode.valueOf(atencion.getVersion())
                : cuerpo.get("version"), actor);
        if (iniciada) {
            return respuestaPsicologia(atencion, auth);
        }
        if (!psicologia.path("contactoEfectivo").isObject()) {
            throw new AtencionAlmaException(HttpStatus.UNPROCESSABLE_ENTITY, "CONTACTO_EFECTIVO_REQUERIDO",
                    "Registre primero el contacto efectivo con la persona.", Map.of());
        }
        Instant ahora = Instant.now();
        ObjectNode datos = ((ObjectNode) atencion.getDatos()).deepCopy();
        ValidacionVioletaAlma.psicologia(datos).put("atencionIniciada", true);
        atencion.setDatos(datos);
        atencion.setVersion(atencion.getVersion() + 1);
        atencion.setFechaActualizacion(ahora);
        atencionService.registrarEvento(atencion, actor, "INICIO_ATENCION_PSICOLOGIA", ahora);
        log.info("Iniciada la atención de Psicología para la novedad {}", idAtencion);
        return respuestaPsicologia(atencion, auth);
    }

    /**
     * Reserva el número del caso antes del primer contacto. Repetirlo devuelve el mismo número.
     * No sube la versión de la novedad. Provisional (P-08): una reserva que no se usa deja libre
     * ese consecutivo y no se reutiliza.
     */
    @Transactional
    public ReservaCaso reservarCaso(String idAtencion, Authentication auth) {
        atencionService.verificarRol(auth, ROLES_ESCRITURA);
        AtencionAlmaAph atencion = buscarNovedad(idAtencion, true);
        Usuario actor = atencionService.usuario(auth);
        verificarGestion(atencion, com.fasterxml.jackson.databind.node.IntNode.valueOf(atencion.getVersion()), actor);
        String reservado = atencion.getDatos().path("psicologia").path("numeroCasoReservado").asText(null);
        if (StringUtils.hasText(reservado)) {
            return new ReservaCaso(reservado, false);
        }
        JsonNode persona = atencion.getDatos().path("persona");
        Boolean casoNuevo = jdbc.queryForObject("""
                SELECT EXISTS (SELECT 1 FROM resolucionrecontactopsicologia
                               WHERE idatencion=:id AND decision='CASO_NUEVO')
                """, new MapSqlParameterSource("id", atencion.getId()), Boolean.class);
        var activos = casosActivos.buscar(persona.path("tipoIdentificacion").asText(),
                persona.path("numeroIdentificacion").asText().toUpperCase(java.util.Locale.ROOT));
        if (!Boolean.TRUE.equals(casoNuevo) && !activos.isEmpty()) {
            throw new AtencionAlmaException(HttpStatus.UNPROCESSABLE_ENTITY, "CASO_ACTIVO_EXISTENTE",
                    "La persona ya tiene un caso activo. Decida si se vincula antes de reservar un número.",
                    Map.of("numeroCaso", activos.getFirst().numeroCaso()));
        }
        String codigo = creacion.reservarCodigo(Instant.now());
        ObjectNode datos = ((ObjectNode) atencion.getDatos()).deepCopy();
        ValidacionVioletaAlma.psicologia(datos).put("numeroCasoReservado", codigo);
        atencion.setDatos(datos);
        log.info("Reservado el caso {} para la novedad {}", codigo, idAtencion);
        return new ReservaCaso(codigo, true);
    }

    JsonNode respuestaPsicologia(AtencionAlmaAph atencion, Authentication auth) {
        ObjectNode respuesta = (ObjectNode) atencionService.respuesta(atencion, auth);
        JsonNode psicologia = atencion.getDatos().path("psicologia");
        if (psicologia.path("persona").isObject() && respuesta.get("persona") instanceof ObjectNode persona) {
            persona.setAll((ObjectNode) psicologia.path("persona").deepCopy());
        }
        respuesta.set("contactoEfectivo", psicologia.path("contactoEfectivo").isObject()
                ? psicologia.path("contactoEfectivo").deepCopy() : objectMapper.nullNode());
        respuesta.put("atencionIniciada", psicologia.path("atencionIniciada").asBoolean(false));
        respuesta.put("numeroCasoReservado", psicologia.path("numeroCasoReservado").asText(null));
        respuesta.remove("notaAph");
        respuesta.remove("solicitante");
        respuesta.remove("aceptaPsicologia");
        respuesta.set("consentimientoAph", respuesta.remove("consentimiento"));
        respuesta.set("notasAph", respuesta.remove("notas"));
        var persona = atencion.getDatos().path("persona");
        var activos = casosActivos.buscarParaRecontacto(persona.path("tipoIdentificacion").asText(),
                persona.path("numeroIdentificacion").asText());
        Boolean resuelto = jdbc.queryForObject("""
                SELECT EXISTS (SELECT 1 FROM resolucionrecontactopsicologia WHERE idatencion=:id)
                """, new MapSqlParameterSource("id", atencion.getId()), Boolean.class);
        boolean recontacto = "PENDIENTE_PSICOLOGIA".equals(atencion.getEstado())
                && !Boolean.TRUE.equals(resuelto) && !activos.isEmpty();
        if ("CERRADO".equals(atencion.getEstado()) && Boolean.TRUE.equals(resuelto)) {
            jdbc.query("""
                    SELECT r.fecha,COALESCE(cp.codigo,c.codigo) AS codigo
                    FROM resolucionrecontactopsicologia r
                    LEFT JOIN casopsicologia cp ON cp.id=r.idcasopsicologia
                    LEFT JOIN caso c ON c.id=r.idcaso
                    WHERE r.idatencion=:id AND r.decision='CONTENCION_PUNTUAL'
                    """, new MapSqlParameterSource("id", atencion.getId()), rs -> {
                if (rs.next()) {
                    ObjectNode cierre = respuesta.putObject("cierre");
                    cierre.put("motivo", "CONTENCION_PUNTUAL");
                    cierre.putNull("observacion");
                    cierre.put("fecha", rs.getTimestamp("fecha").toInstant().toString());
                    respuesta.put("numeroCaso", rs.getString("codigo"));
                }
                return null;
            });
        }
        respuesta.set("casoActivo", recontacto ? objectMapper.valueToTree(activos.getFirst())
                : objectMapper.nullNode());
        respuesta.put("recontacto", recontacto);
        respuesta.put("tomadaPorMi", atencion.getTomadaPorPsicologia() != null
                && atencion.getTomadaPorPsicologia().getId().equals(atencionService.usuario(auth).getId()));
        if (atencion.getTomadaPorPsicologia() == null) {
            respuesta.putNull("tomadaPor");
        } else {
            respuesta.put("tomadaPor", atencion.getTomadaPorPsicologia().getNombre());
        }
        respuesta.set("intentos", objectMapper.valueToTree(
                intentos.findByAtencion_IdOrderByNumeroAsc(atencion.getId()).stream()
                        .map(this::respuestaIntento)
                        .toList()));
        respuesta.put("intentosRealizados", intentos.countByAtencion_Id(atencion.getId()));
        respuesta.put("maximoIntentos", maxIntentos);
        respuesta.put("gestionSimultanea", false);
        return respuesta;
    }

    AtencionAlmaAph buscarNovedad(String idAtencion, boolean bloquear) {
        AtencionAlmaAph atencion = atencionService.buscar(idAtencion, bloquear);
        if (atencion.getFechaDerivacion() == null) {
            throw new AtencionAlmaException(HttpStatus.NOT_FOUND, "NOVEDAD_NO_ENCONTRADA",
                    "No se encontró una novedad derivada a Psicología.", Map.of());
        }
        return atencion;
    }

    void verificarGestion(AtencionAlmaAph atencion, JsonNode version, Usuario actor) {
        if (!"PENDIENTE_PSICOLOGIA".equals(atencion.getEstado())) {
            throw new AtencionAlmaException(HttpStatus.UNPROCESSABLE_ENTITY, "NOVEDAD_CERRADA",
                    "La novedad ya no está pendiente.", Map.of("estado", atencion.getEstado()));
        }
        if (atencion.getTomadaPorPsicologia() == null
                || !atencion.getTomadaPorPsicologia().getId().equals(actor.getId())) {
            throw new AtencionAlmaException(HttpStatus.UNPROCESSABLE_ENTITY, "NOVEDAD_NO_TOMADA",
                    "Tome la novedad antes de registrar acciones sobre ella.",
                    Map.of("tomadaPor", atencion.getTomadaPorPsicologia() == null
                            ? "" : atencion.getTomadaPorPsicologia().getNombre()));
        }
        if (version == null || !version.isIntegralNumber() || !version.canConvertToInt()
                || version.intValue() != atencion.getVersion()) {
            throw new AtencionAlmaException(HttpStatus.CONFLICT, "CONFLICTO_VERSION",
                    "La novedad cambió desde que la abrió.",
                    Map.of("versionActual", atencion.getVersion()));
        }
    }

    private Map<String, String> validarIntento(ObjectNode cuerpo, int numero) {
        Map<String, String> errores = new LinkedHashMap<>();
        JsonNode resultado = cuerpo.get("resultado");
        boolean efectivo = resultado != null && CONTACTO_EFECTIVO.equals(resultado.asText(null));
        if (resultado == null || !resultado.isTextual()
                || (!efectivo && catalogos.findByCatalogoAndCodigoAndActivoTrue("resultados-intento",
                resultado.asText()).isEmpty())) {
            errores.put("resultado", "Seleccione un resultado activo del catálogo.");
        }
        JsonNode inicio = cuerpo.get("inicioAtencion");
        JsonNode concertada = cuerpo.get("fechaConcertada");
        boolean hayConcertada = concertada != null && !concertada.isNull();
        if (!efectivo) {
            if (inicio != null && !inicio.isNull()) {
                errores.put("inicioAtencion", "Solo aplica cuando el resultado es un contacto efectivo.");
            }
            if (hayConcertada) {
                errores.put("fechaConcertada", "Solo aplica cuando el resultado es un contacto efectivo.");
            }
        } else if (inicio == null || !inicio.isTextual() || !Set.of("AHORA", "CONCERTADA").contains(inicio.asText())) {
            errores.put("inicioAtencion", "Indique si la atención inicia ahora o se concierta.");
        } else if ("AHORA".equals(inicio.asText())) {
            if (hayConcertada) {
                errores.put("fechaConcertada", "Solo aplica cuando la atención se concierta.");
            }
        } else if (!hayConcertada || !concertada.isTextual()) {
            errores.put("fechaConcertada", "Indique la fecha y hora concertadas.");
        } else {
            try {
                if (!OffsetDateTime.parse(concertada.asText()).toInstant().isAfter(Instant.now())) {
                    errores.put("fechaConcertada", "La fecha concertada debe ser futura.");
                }
            } catch (DateTimeParseException ex) {
                errores.put("fechaConcertada", "Ingrese una fecha ISO-8601 con zona horaria.");
            }
        }

        JsonNode fecha = cuerpo.get("fechaHora");
        if (fecha == null || !fecha.isTextual()) {
            errores.put("fechaHora", "Indique la fecha y hora del intento.");
        } else {
            try {
                Instant fechaHora = OffsetDateTime.parse(fecha.asText()).toInstant();
                if (fechaHora.isAfter(Instant.now())) {
                    errores.put("fechaHora", "La fecha del intento no puede estar en el futuro.");
                }
            } catch (DateTimeParseException ex) {
                errores.put("fechaHora", "Ingrese una fecha ISO-8601 con zona horaria.");
            }
        }

        JsonNode nota = cuerpo.get("nota");
        if (nota == null || !nota.isTextual() || nota.asText().trim().length() < MIN_NOTA
                || nota.asText().length() > 2000) {
            errores.put("nota", "Escriba una nota de 5 a 2000 caracteres.");
        }

        JsonNode justificacion = cuerpo.get("justificacion");
        // El contacto efectivo no pide justificación, sea cual sea su número de intento.
        if (numero >= 4 && !efectivo && (justificacion == null || !justificacion.isTextual()
                || justificacion.asText().trim().length() < MIN_JUSTIFICACION
                || justificacion.asText().length() > 2000)) {
            errores.put("justificacion", "A partir del cuarto intento se exige una justificación de 10 a 2000 caracteres.");
        }
        return errores;
    }

    Map<String, String> validarPersona(ObjectNode persona) {
        Map<String, String> errores = new LinkedHashMap<>();
        String telefono = textoPersona(persona, "telefonoPrincipal", errores);
        String correo = textoPersona(persona, "correoPersonal", errores);
        String correoInstitucional = textoPersona(persona, "correoInstitucional", errores);
        if (StringUtils.hasText(correoInstitucional) && (correoInstitucional.length() > 150
                || !AtencionAlmaService.esCorreoInstitucional(correoInstitucional))) {
            errores.put("persona.correoInstitucional",
                    "Ingrese un correo institucional de la UdeA o uno de sus subdominios.");
        }
        String ciudad = textoPersona(persona, "ciudad", errores);
        String identidad = textoPersona(persona, "identidadGenero", errores);
        String vinculo = textoPersona(persona, "vinculoUniversidad", errores);
        String fechaNacimiento = textoPersona(persona, "fechaNacimiento", errores);

        JsonNode estratoNodo = persona.get("estrato");
        Integer estrato = null;
        if (estratoNodo != null && !estratoNodo.isNull()) {
            if (!estratoNodo.isIntegralNumber() || !estratoNodo.canConvertToInt()) {
                errores.put("persona.estrato", "Seleccione un estrato entre 1 y 6.");
            } else {
                estrato = estratoNodo.intValue();
            }
        }

        for (var violation : validator.validate(new PersonaDatosValidables(telefono, correo, ciudad, estrato))) {
            errores.put("persona." + violation.getPropertyPath(), violation.getMessage());
        }
        if (fechaNacimiento != null) {
            try {
                LocalDate fecha = LocalDate.parse(fechaNacimiento);
                if (fecha.isBefore(LocalDate.of(1900, 1, 1))
                        || fecha.isAfter(LocalDate.now(ZoneId.of("America/Bogota")))) {
                    errores.put("persona.fechaNacimiento",
                            "Ingrese una fecha entre el 1 de enero de 1900 y hoy.");
                }
            } catch (DateTimeParseException ex) {
                errores.put("persona.fechaNacimiento", "Ingrese la fecha en formato AAAA-MM-DD.");
            }
        }
        if (persona.has("identidadGenero") && persona.get("identidadGenero") != null
                && !persona.get("identidadGenero").isNull() && identidad == null) {
            errores.putIfAbsent("persona.identidadGenero", "Seleccione una identidad de género válida.");
        }
        if (persona.has("vinculoUniversidad") && persona.get("vinculoUniversidad") != null
                && !persona.get("vinculoUniversidad").isNull() && vinculo == null) {
            errores.putIfAbsent("persona.vinculoUniversidad", "Seleccione un vínculo válido.");
        }
        return errores;
    }

    private String textoPersona(ObjectNode persona, String campo, Map<String, String> errores) {
        JsonNode valor = persona.get(campo);
        if (valor == null || valor.isNull()) {
            return null;
        }
        if (!valor.isTextual()) {
            errores.put("persona." + campo, "El valor debe ser texto.");
            return null;
        }
        return valor.textValue();
    }

    private static Set<String> union(Set<String> primero, Set<String> segundo) {
        return java.util.stream.Stream.concat(primero.stream(), segundo.stream())
                .collect(java.util.stream.Collectors.toUnmodifiableSet());
    }

    private IntentoContactoPsicologiaResponse respuestaIntento(IntentoContactoPsicologia intento) {
        return new IntentoContactoPsicologiaResponse("INT-%06d".formatted(intento.getId()),
                intento.getNumero(), intento.getProtocolo(), intento.getFechaHora(), intento.getResultado(),
                intento.getNota(), intento.getJustificacion(), intento.getAutor().getNombre());
    }

    private String protocolo(int numero) {
        return switch (numero) {
            case 1 -> "PROTOCOLO_1";
            case 2 -> "PROTOCOLO_2";
            case 3 -> "PROTOCOLO_3";
            default -> "ADICIONAL";
        };
    }

    private record PersonaDatosValidables(
            @Pattern(regexp = AtencionAlmaService.PATRON_TELEFONO, message = AtencionAlmaService.MENSAJE_TELEFONO)
            String telefonoPrincipal,
            @Email(message = "Ingrese un correo válido.")
            @Size(max = 150, message = "Ingrese máximo 150 caracteres.")
            String correoPersonal,
            @Size(max = 80, message = "Ingrese máximo 80 caracteres.")
            String ciudad,
            @Min(value = 1, message = "Seleccione un estrato entre 1 y 6.")
            @Max(value = 6, message = "Seleccione un estrato entre 1 y 6.")
            Integer estrato) {}
}
