package co.edu.udea.casilda.service;

import co.edu.udea.casilda.dto.request.AtencionAlmaDatos;
import co.edu.udea.casilda.dto.response.DerivacionInternaAlmaResponse;
import co.edu.udea.casilda.dto.response.RutaExternaAlmaResponse;
import co.edu.udea.casilda.exception.AtencionAlmaException;
import co.edu.udea.casilda.model.entity.AtencionAlmaAph;
import co.edu.udea.casilda.model.entity.EventoAtencionAlma;
import co.edu.udea.casilda.model.entity.Usuario;
import co.edu.udea.casilda.repository.AtencionAlmaAphRepository;
import co.edu.udea.casilda.repository.CatalogoAlmaItemRepository;
import co.edu.udea.casilda.repository.ContencionPostCierreRepository;
import co.edu.udea.casilda.repository.DerivacionInternaAlmaRepository;
import co.edu.udea.casilda.repository.EventoAtencionAlmaRepository;
import co.edu.udea.casilda.repository.EvidenciaAtencionAlmaRepository;
import co.edu.udea.casilda.repository.RutaExternaAlmaRepository;
import co.edu.udea.casilda.repository.TipoIdentificacionRepository;
import co.edu.udea.casilda.repository.UsuarioRepository;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

@Service
@RequiredArgsConstructor
@Slf4j
public class AtencionAlmaService {
    private static final Set<String> CAMPOS = Set.of(
            "canalIngreso", "persona", "solicitante", "motivoConsulta", "notaAph",
            "lugarOcurrencia", "aceptaPsicologia");
    static final Set<String> CAMPOS_PERSONA = Set.of("tipoIdentificacion", "numeroIdentificacion",
            "primerNombre", "segundoNombre", "primerApellido", "segundoApellido",
            "fechaNacimiento", "identidadGenero", "vinculoUniversidad",
            "telefonoPrincipal", "correoPersonal", "correoInstitucional", "ciudad", "estrato");
    private static final Pattern CORREO_INSTITUCIONAL_UDEA =
            Pattern.compile("^[^\\s@]+@([a-z0-9-]+\\.)*udea\\.edu\\.co$", Pattern.CASE_INSENSITIVE);
    private static final Set<String> CAMPOS_SOLICITANTE = Set.of(
            "esTercero", "nombres", "apellidos", "telefono", "correo", "parentesco", "parentescoOtro");
    private static final Set<String> EDITABLES = Set.of("BORRADOR", "EN_GESTION_APH");
    /** Regla única de teléfono de Línea Alma: 7 a 10 dígitos, o internacional con + (E.164). */
    public static final String PATRON_TELEFONO = "^(?:[0-9]{7,10}|\\+[1-9][0-9]{6,14})$";
    public static final String MENSAJE_TELEFONO = "Ingrese de 7 a 10 dígitos o un número internacional con +.";

    private final AtencionAlmaAphRepository atenciones;
    private final EventoAtencionAlmaRepository eventos;
    private final EvidenciaAtencionAlmaRepository evidencias;
    private final UsuarioRepository usuarios;
    private final TipoIdentificacionRepository tiposIdentificacion;
    private final CatalogoAlmaItemRepository catalogos;
    private final RutaExternaAlmaRepository rutasExternas;
    private final DerivacionInternaAlmaRepository derivacionesInternas;
    private final ContencionPostCierreRepository contenciones;
    private final JdbcTemplate jdbc;
    private final ObjectMapper objectMapper;
    private final Validator validator;

    @Transactional
    public JsonNode crear(JsonNode request, Authentication auth) {
        verificarRol(auth, RolesAlma.OPERACION_APH);
        ObjectNode datos = comprobarObjeto(request, "", CAMPOS);
        validarTipos(datos);
        validarDatos(datos, false);
        Usuario usuario = usuario(auth);
        Instant ahora = Instant.now();
        AtencionAlmaAph atencion = new AtencionAlmaAph();
        atencion.setCodigo(generarCodigo(ahora));
        atencion.setVersion(1);
        atencion.setEstado("BORRADOR");
        atencion.setTomadaPor(usuario);
        atencion.setDatos(datos.deepCopy());
        atencion.setFechaCreacion(ahora);
        atencion.setFechaActualizacion(ahora);
        actualizarNota(atencion, null, datos, usuario, ahora);
        atenciones.saveAndFlush(atencion);
        registrarEvento(atencion, usuario, "CREACION", ahora);
        log.info("Creada atención APH {}", codigo(atencion));
        return respuesta(atencion, auth);
    }

    @Transactional(readOnly = true)
    public JsonNode obtener(String codigo, Authentication auth) {
        verificarRol(auth, RolesAlma.LECTURA_ATENCION);
        AtencionAlmaAph atencion = buscar(codigo, false);
        if (!puedeConsultarRutas(atencion, auth)) {
            throw sinPermiso("No tiene acceso a esta atención.");
        }
        return respuesta(atencion, auth);
    }

    @Transactional
    public JsonNode actualizar(String codigo, JsonNode request, Authentication auth) {
        verificarRol(auth, RolesAlma.OPERACION_APH);
        ObjectNode patch = comprobarObjeto(request, "", union(CAMPOS, "version"));
        AtencionAlmaAph atencion = buscar(codigo, true);
        verificarPropiedad(atencion, auth);
        verificarVersionYEstado(atencion, patch.get("version"));
        validarTipos(patch);
        JsonNode persona = patch.get("persona");
        if (persona != null && persona.isObject()
                && (persona.has("tipoIdentificacion") || persona.has("numeroIdentificacion"))) {
            throw validacion(Map.of("persona", "El documento no se puede modificar."));
        }
        ObjectNode datos = ((ObjectNode) atencion.getDatos()).deepCopy();
        patch.fields().forEachRemaining(entry -> {
            if ("version".equals(entry.getKey())) {
                return;
            }
            if ("persona".equals(entry.getKey()) && entry.getValue().isObject()) {
                ObjectNode personaActual = (ObjectNode) datos.get("persona");
                entry.getValue().fields().forEachRemaining(campo -> personaActual.set(campo.getKey(), campo.getValue()));
            } else {
                datos.set(entry.getKey(), entry.getValue());
            }
        });
        validarDatos(datos, atencion.getDatos().path("canalIngreso").asText().startsWith("REMISION_"));
        Usuario usuario = usuario(auth);
        Instant ahora = Instant.now();
        actualizarNota(atencion, atencion.getDatos(), datos, usuario, ahora);
        atencion.setDatos(datos);
        atencion.setVersion(atencion.getVersion() + 1);
        atencion.setFechaActualizacion(ahora);
        registrarEvento(atencion, usuario, "ACTUALIZACION", ahora);
        log.info("Actualizada atención APH {}", codigo(atencion));
        return respuesta(atencion, auth);
    }

    @Transactional
    public JsonNode registrarTriaje(String codigo, JsonNode request, Authentication auth) {
        verificarRol(auth, RolesAlma.OPERACION_APH);
        ObjectNode datos = comprobarObjeto(request, "", Set.of(
                "version", "triaje", "peligroInminente", "justificacionOmision"));
        AtencionAlmaAph atencion = buscar(codigo, true);
        verificarPropiedad(atencion, auth);
        verificarVersionYEstado(atencion, datos.get("version"));
        validarTipo(datos, "triaje", JsonNode::isTextual, "");
        validarTipo(datos, "peligroInminente", JsonNode::isBoolean, "");
        validarTipo(datos, "justificacionOmision", JsonNode::isTextual, "");

        String triaje = datos.path("triaje").asText(null);
        boolean peligro = datos.path("peligroInminente").asBoolean(false);
        String justificacion = datos.path("justificacionOmision").asText(null);
        if (triaje != null && !Set.of("ALTO", "MEDIO", "BAJO").contains(triaje)) {
            throw validacion(Map.of("triaje", "Seleccione un triaje válido."));
        }
        if ((triaje == null && justificacion == null)
                || (triaje != null && (justificacion != null || peligro))) {
            throw new AtencionAlmaException(HttpStatus.UNPROCESSABLE_ENTITY, "TRIAJE_REQUERIDO",
                    "Indique el triaje o registre el motivo por el que se omite.", Map.of());
        }
        if (triaje == null && datos.get("peligroInminente") == null) {
            throw validacion(Map.of("peligroInminente", "Indique si hay peligro inminente."));
        }
        if (triaje == null && (justificacion.trim().length() < 10
                || justificacion.length() > 1000)) {
            throw validacion(Map.of("justificacionOmision", "Ingrese una justificación de 10 a 1000 caracteres."));
        }
        if (!StringUtils.hasText(atencion.getDatos().path("motivoConsulta").asText(null))) {
            throw new AtencionAlmaException(HttpStatus.UNPROCESSABLE_ENTITY, "ATENCION_INCOMPLETA",
                    "Complete el motivo de consulta antes de registrar el triaje.",
                    Map.of("motivoConsulta", "Ingrese el motivo de consulta."));
        }
        validarTelefonoParaGestion(atencion);
        Instant ahora = Instant.now();
        boolean cambioEstado = "BORRADOR".equals(atencion.getEstado());
        atencion.setTriaje(triaje);
        atencion.setJustificacionOmisionTriaje(triaje == null ? justificacion : null);
        atencion.setPeligroInminenteOmisionTriaje(triaje == null ? peligro : null);
        atencion.setEstado("EN_GESTION_APH");
        atencion.setVersion(atencion.getVersion() + 1);
        atencion.setFechaActualizacion(ahora);
        registrarEvento(atencion, usuario(auth), cambioEstado ? "CAMBIO_ESTADO" : "ACTUALIZACION", ahora);
        log.info("Registrado triaje de atención APH {}", codigo(atencion));
        return respuesta(atencion, auth);
    }

    @Transactional
    public JsonNode derivarPsicologia(String codigo, JsonNode request, Authentication auth) {
        verificarRol(auth, RolesAlma.OPERACION_APH);
        ObjectNode datos = comprobarObjeto(request, "", Set.of("version", "consentimiento"));
        AtencionAlmaAph atencion = buscar(codigo, true);
        verificarPropiedad(atencion, auth);
        verificarVersionYEstado(atencion, datos.get("version"));
        if (atencion.getTriaje() == null) {
            throw new AtencionAlmaException(HttpStatus.UNPROCESSABLE_ENTITY, "TRIAJE_REQUERIDO",
                    "Registre el triaje antes de derivar a Psicología.", Map.of());
        }
        validarTelefonoParaGestion(atencion);
        Instant ahora = Instant.now();
        // APH no captura el consentimiento informado: lo recoge Psicología en el primer contacto.
        // Si el cliente lo envía de todos modos, se valida y se conserva.
        JsonNode consentimientoEnviado = datos.get("consentimiento");
        if (consentimientoEnviado != null && !consentimientoEnviado.isNull()) {
            ObjectNode consentimiento = validarConsentimiento(consentimientoEnviado, ahora);
            atencion.setConsentimientoMedio(consentimiento.path("medio").asText());
            atencion.setConsentimientoFecha(
                    OffsetDateTime.parse(consentimiento.path("fechaRegistro").asText()).toInstant());
            atencion.setConsentimientoVersion(consentimiento.path("versionTexto").asText());
            atencion.setConsentimientoRecibido(ahora);
        }
        atencion.setFechaDerivacion(ahora);
        atencion.setEstado("PENDIENTE_PSICOLOGIA");
        atencion.setVersion(atencion.getVersion() + 1);
        atencion.setFechaActualizacion(ahora);
        ObjectNode datosAtencion = ((ObjectNode) atencion.getDatos()).deepCopy();
        datosAtencion.put("aceptaPsicologia", true);
        atencion.setDatos(datosAtencion);
        registrarEvento(atencion, usuario(auth), "DERIVACION", ahora);
        ObjectNode resultado = objectMapper.createObjectNode();
        resultado.put("idAtencion", codigo);
        resultado.put("version", atencion.getVersion());
        resultado.put("estado", atencion.getEstado());
        resultado.put("triaje", atencion.getTriaje());
        resultado.put("fechaDerivacion", ahora.toString());
        resultado.set("sla", objectMapper.valueToTree(SlaPsicologia.calcular(atencion.getTriaje(), ahora, ahora)));
        log.info("Derivada atención APH {} a Psicología", codigo);
        return resultado;
    }

    @Transactional
    public JsonNode cerrar(String codigo, JsonNode request, Authentication auth) {
        verificarRol(auth, RolesAlma.OPERACION_APH);
        ObjectNode datos = comprobarObjeto(request, "", Set.of("version", "motivo", "observacion"));
        AtencionAlmaAph atencion = contextoAphPropietario("ATENCION_APH", codigo, auth, true);
        JsonNode version = datos.get("version");
        if (version == null || !version.isIntegralNumber() || !version.canConvertToInt()
                || version.intValue() != atencion.getVersion()) {
            throw new AtencionAlmaException(HttpStatus.CONFLICT, "CONFLICTO_VERSION",
                    "La atención cambió. Recargue antes de continuar.",
                    Map.of("versionActual", atencion.getVersion()));
        }
        if ("PENDIENTE_PSICOLOGIA".equals(atencion.getEstado())
                || ("EN_GESTION_APH".equals(atencion.getEstado())
                && atencion.getDatos().path("aceptaPsicologia").asBoolean(false))) {
            throw new AtencionAlmaException(HttpStatus.UNPROCESSABLE_ENTITY, "PSICOLOGIA_PENDIENTE",
                    "La atención tiene pendiente la gestión de Psicología.", Map.of());
        }
        if (!"EN_GESTION_APH".equals(atencion.getEstado())) {
            throw new AtencionAlmaException(HttpStatus.UNPROCESSABLE_ENTITY, "ATENCION_NO_EDITABLE",
                    "La atención no se puede cerrar en su estado actual.", Map.of("estado", atencion.getEstado()));
        }
        if (rutasExternas.existsByAtencionIdAndEstadoNot(atencion.getId(), "CERRADA")) {
            throw new AtencionAlmaException(HttpStatus.UNPROCESSABLE_ENTITY, "RUTAS_PENDIENTES",
                    "Cierre las rutas externas pendientes antes de cerrar la atención.", Map.of());
        }
        validarTipo(datos, "motivo", JsonNode::isTextual, "");
        validarTipo(datos, "observacion", JsonNode::isTextual, "");
        String motivo = datos.path("motivo").asText(null);
        if (!StringUtils.hasText(motivo)
                || catalogos.findByCatalogoAndCodigoAndActivoTrue("motivos-cierre-aph", motivo).isEmpty()) {
            throw validacion(Map.of("motivo", "Seleccione el motivo de cierre."));
        }
        String observacion = datos.path("observacion").asText(null);
        if (observacion != null && observacion.length() > 1000) {
            throw validacion(Map.of("observacion", "Ingrese hasta 1000 caracteres."));
        }
        Instant ahora = Instant.now();
        ObjectNode datosAtencion = ((ObjectNode) atencion.getDatos()).deepCopy();
        ObjectNode cierre = datosAtencion.putObject("cierre");
        cierre.put("motivo", motivo);
        if (observacion == null) {
            cierre.putNull("observacion");
        } else {
            cierre.put("observacion", observacion);
        }
        cierre.put("fecha", ahora.toString());
        atencion.setDatos(datosAtencion);
        atencion.setEstado("CERRADO");
        atencion.setVersion(atencion.getVersion() + 1);
        atencion.setFechaActualizacion(ahora);
        registrarEvento(atencion, usuario(auth), "CAMBIO_ESTADO", ahora);
        log.info("Cerrada atención APH {}", codigo);
        return respuesta(atencion, auth);
    }

    ObjectNode validarConsentimiento(JsonNode consentimientoNode, Instant ahora) {
        return validarConsentimiento(consentimientoNode, ahora, true);
    }

    ObjectNode validarConsentimiento(JsonNode consentimientoNode, Instant ahora, boolean versionObligatoria) {
        if (consentimientoNode == null || consentimientoNode.isNull()) {
            throw consentimientoRequerido();
        }
        ObjectNode consentimiento = comprobarObjeto(consentimientoNode, "consentimiento",
                Set.of("otorgado", "medio", "fechaRegistro", "versionTexto"));
        validarTipo(consentimiento, "otorgado", JsonNode::isBoolean, "consentimiento.");
        validarTipo(consentimiento, "medio", JsonNode::isTextual, "consentimiento.");
        validarTipo(consentimiento, "fechaRegistro", JsonNode::isTextual, "consentimiento.");
        validarTipo(consentimiento, "versionTexto", JsonNode::isTextual, "consentimiento.");
        if (!consentimiento.path("otorgado").asBoolean(false)
                || !StringUtils.hasText(consentimiento.path("fechaRegistro").asText(null))) {
            throw consentimientoRequerido();
        }
        String medio = consentimiento.path("medio").asText(null);
        if (medio == null || !Set.of("DIGITAL", "VERBAL").contains(medio)) {
            throw validacion(Map.of("consentimiento.medio", "Seleccione un medio de consentimiento válido."));
        }
        String versionTexto = consentimiento.path("versionTexto").asText(null);
        if ((versionObligatoria && !StringUtils.hasText(versionTexto))
                || (StringUtils.hasText(versionTexto)
                && catalogos.findByCatalogoAndCodigoAndActivoTrue("textos-consentimiento", versionTexto)
                .filter(item -> StringUtils.hasText(item.getEtiqueta())).isEmpty())) {
            throw validacion(Map.of("consentimiento.versionTexto",
                    "Seleccione una versión activa del texto oficial de consentimiento."));
        }
        Instant fechaConsentimiento;
        try {
            fechaConsentimiento = OffsetDateTime.parse(consentimiento.path("fechaRegistro").asText()).toInstant();
        } catch (DateTimeParseException ex) {
            throw validacion(Map.of("consentimiento.fechaRegistro", "Ingrese una fecha válida con zona horaria."));
        }
        if (fechaConsentimiento.isAfter(ahora)) {
            throw validacion(Map.of("consentimiento.fechaRegistro", "La fecha no puede estar en el futuro."));
        }
        return consentimiento;
    }

    private AtencionAlmaException consentimientoRequerido() {
        return new AtencionAlmaException(HttpStatus.UNPROCESSABLE_ENTITY, "CONSENTIMIENTO_REQUERIDO",
                "Se requiere consentimiento para realizar esta operación.", Map.of());
    }

    private void verificarVersionYEstado(AtencionAlmaAph atencion, JsonNode version) {
        if (version == null || !version.isIntegralNumber() || !version.canConvertToInt()
                || version.intValue() != atencion.getVersion()) {
            throw new AtencionAlmaException(HttpStatus.CONFLICT, "CONFLICTO_VERSION",
                    "La atención cambió. Recargue antes de continuar.",
                    Map.of("versionActual", atencion.getVersion()));
        }
        if (!EDITABLES.contains(atencion.getEstado())) {
            throw new AtencionAlmaException(HttpStatus.UNPROCESSABLE_ENTITY, "ATENCION_NO_EDITABLE",
                    "La atención no se puede editar en su estado actual.", Map.of("estado", atencion.getEstado()));
        }
    }

    void validarTipos(ObjectNode datos) {
        validarTipo(datos, "canalIngreso", JsonNode::isTextual, "");
        validarTipo(datos, "motivoConsulta", JsonNode::isTextual, "");
        validarTipo(datos, "notaAph", JsonNode::isTextual, "");
        validarTipo(datos, "lugarOcurrencia", JsonNode::isTextual, "");
        validarTipo(datos, "aceptaPsicologia", JsonNode::isBoolean, "");
        JsonNode persona = datos.get("persona");
        if (persona != null && !persona.isNull()) {
            ObjectNode objeto = comprobarObjeto(persona, "persona", CAMPOS_PERSONA);
            CAMPOS_PERSONA.stream().filter(c -> !c.equals("estrato"))
                    .forEach(c -> validarTipo(objeto, c, JsonNode::isTextual, "persona."));
            validarTipo(objeto, "estrato", n -> n.isIntegralNumber() && n.canConvertToInt(), "persona.");
        }
        JsonNode solicitante = datos.get("solicitante");
        if (solicitante != null && !solicitante.isNull()) {
            ObjectNode objeto = comprobarObjeto(solicitante, "solicitante", CAMPOS_SOLICITANTE);
            CAMPOS_SOLICITANTE.stream().filter(c -> !c.equals("esTercero"))
                    .forEach(c -> validarTipo(objeto, c, JsonNode::isTextual, "solicitante."));
            validarTipo(objeto, "esTercero", JsonNode::isBoolean, "solicitante.");
        }
    }

    void validarDatos(ObjectNode datos, boolean remision) {
        AtencionAlmaDatos dto;
        try {
            dto = objectMapper.treeToValue(datos, AtencionAlmaDatos.class);
        } catch (JsonProcessingException ex) {
            throw validacion(Map.of("request", "Los datos no tienen el formato esperado."));
        }
        Map<String, String> errores = new LinkedHashMap<>();
        for (ConstraintViolation<AtencionAlmaDatos> violation : validator.validate(dto)) {
            errores.put(violation.getPropertyPath().toString(), violation.getMessage());
        }
        if (StringUtils.hasText(dto.getCanalIngreso())
                && !(remision ? Set.of("REMISION_EA", "REMISION_SPYB", "REMISION_UAD", "REMISION_REPORTE")
                              : Set.of("LLAMADA", "WHATSAPP")).contains(dto.getCanalIngreso())) {
            errores.put("canalIngreso", "Seleccione un canal de ingreso válido.");
        }
        if (StringUtils.hasText(dto.getLugarOcurrencia())
                && !Set.of("DENTRO_UDEA", "FUERA_UDEA").contains(dto.getLugarOcurrencia())) {
            errores.put("lugarOcurrencia", "Seleccione un lugar de ocurrencia válido.");
        }
        if (dto.getPersona() != null) {
            AtencionAlmaDatos.Persona persona = dto.getPersona();
            String tipo = persona.getTipoIdentificacion();
            String numero = persona.getNumeroIdentificacion();
            if (StringUtils.hasText(tipo) && tiposIdentificacion.findByCodigo(tipo)
                    .filter(t -> Boolean.TRUE.equals(t.getActivo())).isEmpty()) {
                errores.put("persona.tipoIdentificacion", "Seleccione un tipo de documento activo.");
            }
            if (StringUtils.hasText(tipo) && StringUtils.hasText(numero)) {
                int maximo = switch (tipo) {
                    case "CC" -> 10;
                    case "TI", "RC" -> 11;
                    case "CE" -> 6;
                    case "PA", "PAS", "SC", "CD" -> 16;
                    case "PEP" -> 15;
                    case "NUIP" -> 10;
                    default -> 20;
                };
                String patron = Set.of("CE", "PA", "PAS", "SC", "CD").contains(tipo)
                        ? "[A-Za-z0-9]+" : "[0-9]+";
                if (numero.length() < 4 || numero.length() > maximo || !numero.matches(patron)) {
                    errores.put("persona.numeroIdentificacion", "Revise el número de documento.");
                }
            }
            String fechaNacimiento = persona.getFechaNacimiento();
            if (StringUtils.hasText(fechaNacimiento)) {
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
            String correoInstitucional = persona.getCorreoInstitucional();
            if (StringUtils.hasText(correoInstitucional) && !esCorreoInstitucional(correoInstitucional)) {
                errores.put("persona.correoInstitucional",
                        "Ingrese un correo institucional de la UdeA o uno de sus subdominios.");
            }
        }
        if (dto.getSolicitante() != null) {
            AtencionAlmaDatos.Solicitante solicitante = dto.getSolicitante();
            if (Boolean.TRUE.equals(solicitante.getEsTercero())
                    && !StringUtils.hasText(solicitante.getParentesco())) {
                errores.put("solicitante.parentesco", "Seleccione la relación con la persona atendida.");
            }
        }
        if (!errores.isEmpty()) {
            throw validacion(errores);
        }
    }

    ObjectNode comprobarObjeto(JsonNode node, String campo, Set<String> permitidos) {
        if (!(node instanceof ObjectNode objeto)) {
            throw validacion(Map.of(campo.isEmpty() ? "request" : campo, "Se esperaba un objeto."));
        }
        objeto.fieldNames().forEachRemaining(nombre -> {
            if (!permitidos.contains(nombre)) {
                throw validacion(Map.of(campo.isEmpty() ? nombre : campo + "." + nombre, "Campo no permitido."));
            }
        });
        return objeto;
    }

    void validarTipo(ObjectNode objeto, String campo, java.util.function.Predicate<JsonNode> tipo, String prefijo) {
        JsonNode valor = objeto.get(campo);
        if (valor != null && !valor.isNull() && !tipo.test(valor)) {
            throw validacion(Map.of(prefijo + campo, "El valor no tiene el formato esperado."));
        }
    }

    private Set<String> union(Set<String> valores, String adicional) {
        java.util.HashSet<String> resultado = new java.util.HashSet<>(valores);
        resultado.add(adicional);
        return resultado;
    }

    AtencionAlmaAph buscar(String codigo, boolean bloquear) {
        if (!codigo.matches("ALMA-\\d{4}-\\d{6}")) {
            throw noEncontrada();
        }
        return (bloquear ? atenciones.findByCodigoForUpdate(codigo) : atenciones.findByCodigo(codigo))
                .orElseThrow(this::noEncontrada);
    }

    void verificarPropiedad(AtencionAlmaAph atencion, Authentication auth) {
        // Operaciones de escritura de APH: ADMIN sin restricción; APH solo sobre las atenciones que tomó.
        if (!puedeGestionarComoAph(atencion, auth)) {
            throw sinPermiso("No tiene acceso a esta atención.");
        }
    }

    void verificarRol(Authentication auth, Set<String> roles) {
        boolean permitido = auth != null && auth.getAuthorities().stream()
                .anyMatch(a -> roles.stream().anyMatch(rol -> a.getAuthority().equals("ROLE_" + rol)));
        if (!permitido) {
            throw sinPermiso("No tiene permiso para realizar esta acción.");
        }
    }

    static boolean esCorreoInstitucional(String correo) {
        return correo != null && CORREO_INSTITUCIONAL_UDEA.matcher(correo.trim()).matches();
    }

    AtencionAlmaException sinPermiso(String mensaje) {
        return new AtencionAlmaException(HttpStatus.FORBIDDEN, "SIN_PERMISO", mensaje, Map.of());
    }

    Usuario usuario(Authentication auth) {
        return usuarios.findByEmailIgnoreCase(auth.getName())
                .orElseThrow(() -> new IllegalStateException("No se encontró el usuario autenticado"));
    }

    private void actualizarNota(AtencionAlmaAph atencion, JsonNode anterior, JsonNode nuevo,
                                Usuario usuario, Instant ahora) {
        String antes = anterior == null ? null : anterior.path("notaAph").asText(null);
        String despues = nuevo.path("notaAph").asText(null);
        if (!java.util.Objects.equals(antes, despues)) {
            atencion.setFechaNota(StringUtils.hasText(despues) ? ahora : null);
            atencion.setAutorNota(StringUtils.hasText(despues) ? usuario : null);
        }
    }

    void registrarEvento(AtencionAlmaAph atencion, Usuario usuario, String accion, Instant fecha) {
        EventoAtencionAlma evento = new EventoAtencionAlma();
        evento.setAtencion(atencion);
        evento.setUsuario(usuario);
        evento.setAccion(accion);
        evento.setDetalle(detalleSeguro(atencion, accion));
        evento.setFecha(fecha);
        eventos.save(evento);
    }

    private String detalleSeguro(AtencionAlmaAph atencion, String accion) {
        return switch (accion) {
            case "CREACION" -> {
                if ("PENDIENTE_APH".equals(atencion.getEstado())) {
                    String origen = atencion.getDatosRemision() == null
                            ? null : atencion.getDatosRemision().path("origen").asText(null);
                    String detalle = StringUtils.hasText(origen)
                            ? "Se recibió una remisión APH de origen " + origen + "."
                            : "Se recibió una remisión APH.";
                    if (atencion.getDatosRemision() != null
                            && atencion.getDatosRemision().path("peligroInminente").asBoolean(false)
                            && !atencion.getDatosRemision().hasNonNull("consentimiento")) {
                        detalle += " Se aplicó la excepción de consentimiento por peligro inminente.";
                    }
                    yield detalle;
                }
                yield "Se creó la atención APH en estado borrador.";
            }
            case "CAMBIO_ESTADO" -> "CERRADO".equals(atencion.getEstado())
                    && "NO_CONTACTO".equals(atencion.getDatos().path("cierre").path("motivo").asText())
                    && !atencion.getDatos().path("cierre").hasNonNull("numeroCaso")
                    ? "La atención se cerró por agotamiento del protocolo de contacto."
                    : "La atención cambió al estado " + atencion.getEstado() + ".";
            case "DERIVACION" -> {
                if ("PENDIENTE_PSICOLOGIA".equals(atencion.getEstado())) {
                    yield "La atención fue derivada a Psicología; triaje: " + atencion.getTriaje() + ".";
                }
                yield "Se registró una derivación relacionada con la atención APH.";
            }
            case "TOMA_PSICOLOGIA" -> "Novedad tomada por Psicología.";
            case "LIBERACION_PSICOLOGIA" -> "Novedad liberada en la bandeja de Psicología.";
            case "INTENTO_PSICOLOGIA" -> "Se registró un intento de contacto en Psicología.";
            case "RESOLUCION_PSICOLOGIA" -> "Psicología gestionó la atención.";
            case "ACTUALIZACION" -> "Se actualizaron datos de la atención APH.";
            case "NOTA" -> "Se registró una nota de contención post-cierre.";
            default -> "Se registró una acción en la atención APH.";
        };
    }

    ObjectNode respuesta(AtencionAlmaAph atencion, Authentication auth) {
        ObjectNode salida = ((ObjectNode) atencion.getDatos()).deepCopy();
        // Bloque propio de Psicología (caracterización ampliada, contacto efectivo, reserva del caso).
        salida.remove("psicologia");
        salida.put("idAtencion", codigo(atencion));
        salida.put("version", atencion.getVersion());
        salida.put("estado", atencion.getEstado());
        String canal = salida.path("canalIngreso").asText();
        if (canal.startsWith("REMISION_")) {
            salida.put("origenRemision", canal.substring("REMISION_".length()));
        } else {
            salida.putNull("origenRemision");
        }
        if (atencion.getTriaje() == null) {
            salida.putNull("triaje");
        } else {
            salida.put("triaje", atencion.getTriaje());
        }
        if (atencion.getJustificacionOmisionTriaje() == null) {
            salida.putNull("omisionTriaje");
        } else {
            ObjectNode omision = salida.putObject("omisionTriaje");
            omision.put("peligroInminente", Boolean.TRUE.equals(atencion.getPeligroInminenteOmisionTriaje()));
            omision.put("justificacion", atencion.getJustificacionOmisionTriaje());
        }
        if (atencion.getFechaDerivacion() == null || atencion.getConsentimientoFecha() == null) {
            // Sin consentimiento (APH ya no lo captura) la atención derivada responde `consentimiento: null`.
            salida.putNull("consentimiento");
        } else {
            ObjectNode consentimiento = salida.putObject("consentimiento");
            consentimiento.put("otorgado", true);
            consentimiento.put("medio", atencion.getConsentimientoMedio());
            consentimiento.put("fechaRegistro", atencion.getConsentimientoFecha().toString());
            consentimiento.put("versionTexto", atencion.getConsentimientoVersion());
        }
        if (atencion.getFechaDerivacion() == null) {
            salida.putNull("fechaDerivacion");
            salida.putNull("sla");
        } else {
            salida.put("fechaDerivacion", atencion.getFechaDerivacion().toString());
            salida.set("sla", objectMapper.valueToTree(SlaPsicologia.calcular(
                    atencion.getTriaje(), atencion.getFechaDerivacion(), Instant.now())));
        }
        if (atencion.getTomadaPor() == null) {
            salida.putNull("tomadaPor");
        } else {
            salida.put("tomadaPor", atencion.getTomadaPor().getNombre());
        }
        if (!salida.has("cierre")) {
            salida.putNull("cierre");
        }
        if (Set.of("ABIERTO_ACTIVO", "EN_SEGUIMIENTO").contains(atencion.getEstado())) {
            var numeros = jdbc.query("""
                    SELECT codigo FROM (
                    SELECT COALESCE(cp.codigo, c.codigo) AS codigo, 1 AS prioridad
                    FROM primercontactopsicologia pc
                    LEFT JOIN casopsicologia cp ON cp.id=pc.idcasopsicologia
                    LEFT JOIN caso c ON c.id=pc.idcaso
                    WHERE pc.idatencion=?
                    UNION ALL
                    SELECT COALESCE(cp.codigo, c.codigo) AS codigo, 2 AS prioridad
                    FROM resolucionrecontactopsicologia r
                    LEFT JOIN casopsicologia cp ON cp.id=r.idcasopsicologia
                    LEFT JOIN caso c ON c.id=r.idcaso
                    WHERE r.idatencion=? AND r.decision <> 'CASO_NUEVO'
                    ) vinculaciones ORDER BY prioridad
                    """, (rs, row) -> rs.getString("codigo"), atencion.getId(), atencion.getId());
            if (numeros.isEmpty()) salida.putNull("numeroCaso");
            else salida.put("numeroCaso", numeros.getFirst());
        } else {
            salida.putNull("numeroCaso");
        }
        salida.putNull("gestionSimultanea");
        salida.put("fechaCreacion", atencion.getFechaCreacion().toString());
        salida.put("fechaActualizacion", atencion.getFechaActualizacion().toString());
        var archivos = salida.putArray("evidencias");
        evidencias.findByAtencionIdOrderByIdAsc(atencion.getId()).forEach(evidencia -> {
            ObjectNode archivo = archivos.addObject();
            archivo.put("idEvidencia", "EVI-%04d".formatted(evidencia.getId()));
            archivo.put("nombre", evidencia.getNombreOriginal());
            archivo.put("tipo", evidencia.getTipoContenido());
            archivo.put("tamanoBytes", evidencia.getTamanoBytes());
            archivo.put("fechaRegistro", evidencia.getFechaRegistro().toString());
        });
        var notas = salida.putArray("notas");
        if (atencion.getFechaNota() != null) {
            ObjectNode nota = notas.addObject();
            nota.put("idNota", "NOTA-" + atencion.getId());
            nota.put("tipoOrigen", "APH");
            nota.put("contenido", atencion.getDatos().path("notaAph").asText());
            nota.put("fechaRegistro", atencion.getFechaNota().toString());
            nota.put("autor", atencion.getAutorNota().getNombre());
        }
        contenciones.findByAtencionIdOrderByFechaRegistroAscIdAsc(atencion.getId()).forEach(contencion -> {
            ObjectNode nota = notas.addObject();
            nota.put("idNota", "CON-%04d".formatted(contencion.getId()));
            nota.put("tipoOrigen", "POST_CIERRE");
            nota.put("contenido", contencion.getNota());
            nota.put("fechaRegistro", contencion.getFechaRegistro().toString());
            nota.put("autor", contencion.getAutor().getNombre());
        });
        var derivaciones = salida.putArray("derivaciones");
        var rutas = salida.putArray("rutasExternas");
        if (puedeConsultarRutas(atencion, auth)) {
            derivacionesInternas.findByAtencionIdOrderByIdAsc(atencion.getId()).stream()
                    .map(DerivacionInternaAlmaResponse::desde)
                    .forEach(derivacion -> derivaciones.add(objectMapper.valueToTree(derivacion)));
            rutasExternas.findByAtencionIdOrderByIdAsc(atencion.getId()).stream()
                    .map(RutaExternaAlmaResponse::desde)
                    .forEach(ruta -> rutas.add(objectMapper.valueToTree(ruta)));
        }
        return salida;
    }

    boolean puedeConsultarRutas(AtencionAlmaAph atencion, Authentication auth) {
        if (RolesAlma.tieneAlguno(auth, RolesAlma.LECTURA_GLOBAL)) {
            return true;
        }
        return RolesAlma.tiene(auth, RolesAlma.APH)
                && atencion.getTomadaPor() != null
                && atencion.getTomadaPor().getId().equals(usuario(auth).getId());
    }

    /** ADMIN, o APH sobre una atención que tomó. */
    boolean puedeGestionarComoAph(AtencionAlmaAph atencion, Authentication auth) {
        if (RolesAlma.tiene(auth, RolesAlma.ADMIN)) {
            return true;
        }
        return RolesAlma.tiene(auth, RolesAlma.APH)
                && atencion.getTomadaPor() != null
                && atencion.getTomadaPor().getId().equals(usuario(auth).getId());
    }

    AtencionAlmaAph contextoAphPropietario(String tipo, String codigo, Authentication auth, boolean bloquear) {
        if (!"ATENCION_APH".equals(tipo)) {
            throw validacion(Map.of("tipoContexto", "Seleccione una atención APH."));
        }
        if (!StringUtils.hasText(codigo)) {
            throw validacion(Map.of("idContexto", "Indique la atención."));
        }
        AtencionAlmaAph atencion = buscar(codigo, bloquear);
        if (!puedeGestionarComoAph(atencion, auth)) {
            throw sinPermiso("No tiene acceso a esta atención.");
        }
        return atencion;
    }

    void verificarAbiertaParaRutas(AtencionAlmaAph atencion) {
        if ("CERRADO".equals(atencion.getEstado()) || "PENDIENTE_APH".equals(atencion.getEstado())) {
            throw new AtencionAlmaException(HttpStatus.UNPROCESSABLE_ENTITY, "ATENCION_NO_EDITABLE",
                    "La atención no admite cambios en su estado actual.", Map.of("estado", atencion.getEstado()));
        }
    }

    private String codigo(AtencionAlmaAph atencion) {
        return atencion.getCodigo();
    }

    /** Un reporte puede llegar solo con correo: entonces el celular no se exige para gestionar la atención. */
    static boolean seContactaPorCorreo(JsonNode datos) {
        return "REMISION_REPORTE".equals(datos.path("canalIngreso").asText())
                && !StringUtils.hasText(datos.path("persona").path("telefonoPrincipal").asText(null))
                && StringUtils.hasText(datos.path("persona").path("correoPersonal").asText(null));
    }

    private void validarTelefonoParaGestion(AtencionAlmaAph atencion) {
        if (seContactaPorCorreo(atencion.getDatos())) {
            return;
        }
        String telefono = atencion.getDatos().path("persona").path("telefonoPrincipal").asText(null);
        if (telefono == null || !telefono.matches(PATRON_TELEFONO)) {
            throw validacion(Map.of("persona.telefonoPrincipal", MENSAJE_TELEFONO));
        }
    }

    String generarCodigo(Instant fecha) {
        int anio = fecha.atZone(ZoneOffset.UTC).getYear();
        var numeros = jdbc.queryForList("""
                INSERT INTO consecutivoatencionalma (anio, ultimo) VALUES (?, 1)
                ON CONFLICT (anio) DO UPDATE SET ultimo = consecutivoatencionalma.ultimo + 1
                WHERE consecutivoatencionalma.ultimo < 999999
                RETURNING ultimo
                """, Integer.class, anio);
        if (numeros.isEmpty()) {
            throw new IllegalStateException("Se agotó el consecutivo anual de atenciones APH");
        }
        return "ALMA-%04d-%06d".formatted(anio, numeros.get(0));
    }

    private AtencionAlmaException noEncontrada() {
        return new AtencionAlmaException(HttpStatus.NOT_FOUND, "ATENCION_NO_ENCONTRADA",
                "No se encontró la atención.", Map.of());
    }

    AtencionAlmaException validacion(Map<String, String> detalles) {
        return new AtencionAlmaException(HttpStatus.BAD_REQUEST, "VALIDACION",
                "Revise los datos marcados e intente de nuevo.", detalles);
    }
}
