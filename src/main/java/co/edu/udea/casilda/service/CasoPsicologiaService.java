package co.edu.udea.casilda.service;

import co.edu.udea.casilda.exception.AtencionAlmaException;
import co.edu.udea.casilda.model.entity.AtencionAlmaAph;
import co.edu.udea.casilda.model.entity.CasoPsicologia;
import co.edu.udea.casilda.model.entity.ContencionPostCierre;
import co.edu.udea.casilda.model.entity.SeguimientoCasoPsicologia;
import co.edu.udea.casilda.model.entity.Usuario;
import co.edu.udea.casilda.repository.AtencionAlmaAphRepository;
import co.edu.udea.casilda.repository.CasoPsicologiaRepository;
import co.edu.udea.casilda.repository.CatalogoAlmaItemRepository;
import co.edu.udea.casilda.repository.ContencionPostCierreRepository;
import co.edu.udea.casilda.repository.SeguimientoCasoPsicologiaRepository;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Ciclo del caso de Psicología de Línea Alma (casos CAS- de la tabla casopsicologia): expediente,
 * seguimientos y cierre. Las atenciones APH vinculadas cambian de estado desde aquí: el servidor es
 * quien asigna EN_SEGUIMIENTO (primer seguimiento) y CERRADO (cierre del caso).
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class CasoPsicologiaService {
    private static final Set<String> NIVELES_RIESGO = Set.of("ALTO", "MEDIO", "BAJO");
    private static final int MIN_NOTA = 5;
    private static final int MAX_NOTA = 3000;
    private static final int MIN_OBSERVACION_OTRO = 10;
    private static final int MAX_OBSERVACION = 2000;
    static final String CATALOGO_MOTIVOS = "motivos-cierre-psicologia";

    private final AtencionAlmaService atencionService;
    private final CasoPsicologiaRepository casos;
    private final SeguimientoCasoPsicologiaRepository seguimientos;
    private final AtencionAlmaAphRepository atenciones;
    private final ContencionPostCierreRepository contenciones;
    private final CatalogoAlmaItemRepository catalogos;
    private final AuditoriaCasoPsicologiaService auditoria;
    private final JdbcTemplate jdbc;
    private final ObjectMapper objectMapper;

    private record PrimerContacto(long id, Instant fecha, String autor, JsonNode datos) {}

    @Transactional(readOnly = true)
    public JsonNode obtener(String numeroCaso, Authentication auth) {
        atencionService.verificarRol(auth, RolesAlma.LECTURA_PSICOLOGIA);
        return respuesta(buscar(numeroCaso, false));
    }

    @Transactional
    public JsonNode registrarSeguimiento(String numeroCaso, JsonNode request, Authentication auth) {
        atencionService.verificarRol(auth, RolesAlma.ESCRITURA_PSICOLOGIA);
        ObjectNode cuerpo = atencionService.comprobarObjeto(request, "",
                Set.of("version", "nota", "valoracionRiesgo", "deseaContinuar", "proximoControl"));
        CasoPsicologia caso = buscar(numeroCaso, true);
        if ("CERRADO".equals(caso.getEstado())) {
            throw new AtencionAlmaException(HttpStatus.UNPROCESSABLE_ENTITY, "CASO_CERRADO",
                    "El caso está cerrado: no admite nuevos seguimientos.", Map.of("estado", caso.getEstado()));
        }
        verificarVersion(caso, cuerpo.get("version"));

        Instant ahora = Instant.now();
        Map<String, String> errores = new LinkedHashMap<>();
        JsonNode nota = cuerpo.get("nota");
        if (nota == null || !nota.isTextual() || nota.asText().trim().length() < MIN_NOTA
                || nota.asText().length() > MAX_NOTA) {
            errores.put("nota", "Escriba una nota de 5 a 3000 caracteres.");
        }
        JsonNode riesgo = cuerpo.get("valoracionRiesgo");
        if (riesgo == null || !riesgo.isTextual() || !NIVELES_RIESGO.contains(riesgo.asText())) {
            errores.put("valoracionRiesgo", "Seleccione la valoración del riesgo.");
        }
        JsonNode continuar = cuerpo.get("deseaContinuar");
        if (continuar == null || !continuar.isBoolean()) {
            errores.put("deseaContinuar", "Indique si la persona desea continuar.");
        }
        Instant proximoControl = null;
        if (continuar != null && continuar.isBoolean() && continuar.booleanValue()) {
            JsonNode control = cuerpo.get("proximoControl");
            if (control == null || !control.isTextual() || !StringUtils.hasText(control.asText())) {
                errores.put("proximoControl", "Programe la fecha y hora del próximo control.");
            } else {
                try {
                    proximoControl = OffsetDateTime.parse(control.asText()).toInstant();
                    if (!proximoControl.isAfter(ahora)) {
                        errores.put("proximoControl", "El próximo control debe ser una fecha futura.");
                    }
                } catch (DateTimeParseException ex) {
                    errores.put("proximoControl", "Programe la fecha y hora del próximo control.");
                }
            }
        }
        if (!errores.isEmpty()) {
            throw new AtencionAlmaException(HttpStatus.BAD_REQUEST, "VALIDACION",
                    "Revise los datos del seguimiento.", errores);
        }

        Usuario actor = atencionService.usuario(auth);
        boolean deseaContinuar = continuar.booleanValue();
        List<AtencionAlmaAph> vinculadas = atencionesVinculadas(caso);
        SeguimientoCasoPsicologia seguimiento = new SeguimientoCasoPsicologia();
        seguimiento.setCaso(caso);
        seguimiento.setNumero((int) seguimientos.countByCaso_Id(caso.getId()) + 1);
        seguimiento.setTipo("REGULAR");
        seguimiento.setFecha(ahora);
        seguimiento.setNota(nota.asText().trim());
        seguimiento.setValoracionRiesgo(riesgo.asText());
        seguimiento.setDeseaContinuar(deseaContinuar);
        seguimiento.setProximoControl(deseaContinuar ? proximoControl : null);
        if (deseaContinuar) {
            // Provisional: el recordatorio queda registrado pero no se envía ningún correo.
            String correo = correoPersonal(vinculadas);
            seguimiento.setRecordatorioEstado(correo == null ? "SIN_CORREO" : "PENDIENTE");
            seguimiento.setRecordatorioCorreo(correo);
        }
        seguimiento.setAutor(actor);
        seguimientos.saveAndFlush(seguimiento);

        caso.setEstado(deseaContinuar ? "ACTIVO" : "EN_CIERRE");
        caso.setProximoControl(deseaContinuar ? proximoControl : null);
        caso.setVersion(caso.getVersion() + 1);
        caso.setFechaActualizacion(ahora);
        for (AtencionAlmaAph atencion : vinculadas) {
            if (!"CERRADO".equals(atencion.getEstado()) && !"EN_SEGUIMIENTO".equals(atencion.getEstado())) {
                atencion.setEstado("EN_SEGUIMIENTO");
                atencion.setVersion(atencion.getVersion() + 1);
                atencion.setFechaActualizacion(ahora);
                atencionService.registrarEvento(atencion, actor, "CAMBIO_ESTADO", ahora);
            }
        }
        auditoria.registrar(caso, actor, "NOTA",
                "Se registró el seguimiento " + seguimiento.getNumero() + " del caso.", ahora);
        casos.saveAndFlush(caso);
        log.info("Registrado seguimiento {} del caso {}", seguimiento.getNumero(), caso.getCodigo());
        return respuesta(caso);
    }

    @Transactional
    public JsonNode cerrar(String numeroCaso, JsonNode request, Authentication auth) {
        atencionService.verificarRol(auth, RolesAlma.ESCRITURA_PSICOLOGIA);
        ObjectNode cuerpo = atencionService.comprobarObjeto(request, "", Set.of("version", "motivo", "observacion"));
        CasoPsicologia caso = buscar(numeroCaso, true);
        if ("CERRADO".equals(caso.getEstado())) {
            throw new AtencionAlmaException(HttpStatus.UNPROCESSABLE_ENTITY, "CASO_CERRADO",
                    "El caso ya está cerrado.", Map.of("estado", caso.getEstado()));
        }
        verificarVersion(caso, cuerpo.get("version"));

        Map<String, String> errores = new LinkedHashMap<>();
        JsonNode motivoNodo = cuerpo.get("motivo");
        String motivo = motivoNodo != null && motivoNodo.isTextual() ? motivoNodo.asText() : null;
        if (motivo == null || catalogos.findByCatalogoAndCodigoAndActivoTrue(CATALOGO_MOTIVOS, motivo).isEmpty()) {
            errores.put("motivo", "Seleccione el motivo de cierre.");
        }
        JsonNode observacionNodo = cuerpo.get("observacion");
        String observacion = null;
        if (observacionNodo != null && !observacionNodo.isNull()) {
            if (!observacionNodo.isTextual()) {
                errores.put("observacion", "El valor debe ser texto.");
            } else if (observacionNodo.asText().length() > MAX_OBSERVACION) {
                errores.put("observacion", "Ingrese máximo 2000 caracteres.");
            } else if (StringUtils.hasText(observacionNodo.asText())) {
                observacion = observacionNodo.asText().trim();
            }
        }
        if ("OTRO".equals(motivo) && !errores.containsKey("observacion")
                && (observacion == null || observacion.length() < MIN_OBSERVACION_OTRO)) {
            errores.put("observacion", "Describa el motivo de cierre.");
        }
        if (!errores.isEmpty()) {
            throw new AtencionAlmaException(HttpStatus.BAD_REQUEST, "VALIDACION",
                    "Revise los datos del cierre.", errores);
        }

        Usuario actor = atencionService.usuario(auth);
        Instant ahora = Instant.now();
        caso.setEstado("CERRADO");
        caso.setProximoControl(null);
        caso.setMotivoCierre(motivo);
        caso.setObservacionCierre(observacion);
        caso.setFechaCierre(ahora);
        caso.setCerradoPor(actor);
        caso.setVersion(caso.getVersion() + 1);
        caso.setFechaActualizacion(ahora);
        for (AtencionAlmaAph atencion : atencionesVinculadas(caso)) {
            if (!"CERRADO".equals(atencion.getEstado())) {
                ObjectNode datos = ((ObjectNode) atencion.getDatos()).deepCopy();
                ObjectNode cierre = datos.putObject("cierre");
                cierre.put("motivo", motivo);
                if (observacion == null) {
                    cierre.putNull("observacion");
                } else {
                    cierre.put("observacion", observacion);
                }
                cierre.put("fecha", ahora.toString());
                // Distingue el cierre heredado del caso del cierre por protocolo de intentos.
                cierre.put("numeroCaso", caso.getCodigo());
                atencion.setDatos(datos);
                atencion.setEstado("CERRADO");
                atencion.setVersion(atencion.getVersion() + 1);
                atencion.setFechaActualizacion(ahora);
                atencionService.registrarEvento(atencion, actor, "CAMBIO_ESTADO", ahora);
            }
        }
        auditoria.registrar(caso, actor, "CAMBIO_ESTADO", "Se cerró el caso.", ahora);
        casos.saveAndFlush(caso);
        log.info("Cerrado caso de Psicología {}", caso.getCodigo());
        return respuesta(caso);
    }

    /** Expediente para el PDF: solo con el caso cerrado. Deja constancia de la descarga en la auditoría. */
    @Transactional
    public JsonNode expedienteParaPdf(String numeroCaso, Authentication auth) {
        atencionService.verificarRol(auth, RolesAlma.LECTURA_PSICOLOGIA);
        CasoPsicologia caso = buscar(numeroCaso, false);
        if (!"CERRADO".equals(caso.getEstado())) {
            throw new AtencionAlmaException(HttpStatus.UNPROCESSABLE_ENTITY, "PDF_NO_DISPONIBLE",
                    "El PDF está disponible cuando el caso se cierra.", Map.of("estado", caso.getEstado()));
        }
        auditoria.registrar(caso, atencionService.usuario(auth), "EXPORTACION",
                "Se descargó el expediente del caso en PDF.", Instant.now());
        return respuesta(caso);
    }

    String etiquetaMotivo(String codigo) {
        return catalogos.findByCatalogoOrderByIdAsc(CATALOGO_MOTIVOS).stream()
                .filter(item -> item.getCodigo().equals(codigo))
                .map(item -> item.getEtiqueta()).findFirst().orElse(codigo);
    }

    CasoPsicologia buscar(String numeroCaso, boolean bloquear) {
        if (numeroCaso == null || !numeroCaso.matches("CAS-\\d{4}-\\d{6}")) {
            throw noEncontrado();
        }
        return (bloquear ? casos.findWithLockByCodigo(numeroCaso) : casos.findByCodigo(numeroCaso))
                .orElseThrow(this::noEncontrado);
    }

    private AtencionAlmaException noEncontrado() {
        return new AtencionAlmaException(HttpStatus.NOT_FOUND, "CASO_NO_ENCONTRADO",
                "No encontramos el caso solicitado.", Map.of());
    }

    private void verificarVersion(CasoPsicologia caso, JsonNode version) {
        if (version == null || !version.isIntegralNumber() || !version.canConvertToInt()
                || version.intValue() != caso.getVersion()) {
            throw new AtencionAlmaException(HttpStatus.CONFLICT, "CONFLICTO_VERSION",
                    "El caso cambió desde que lo abrió.", Map.of("versionActual", caso.getVersion()));
        }
    }

    private List<AtencionAlmaAph> atencionesVinculadas(CasoPsicologia caso) {
        List<Long> ids = jdbc.queryForList("""
                SELECT idatencion FROM primercontactopsicologia WHERE idcasopsicologia = ?
                UNION
                SELECT idatencion FROM resolucionrecontactopsicologia WHERE idcasopsicologia = ?
                """, Long.class, caso.getId(), caso.getId());
        List<AtencionAlmaAph> vinculadas = new ArrayList<>(atenciones.findAllById(ids));
        vinculadas.sort(Comparator.comparing(AtencionAlmaAph::getFechaCreacion).thenComparing(AtencionAlmaAph::getId));
        return vinculadas;
    }

    private List<PrimerContacto> primerosContactos(CasoPsicologia caso) {
        return jdbc.query("""
                SELECT pc.id, pc.fecharegistro, u.nombre, pc.datos::text AS datos
                FROM primercontactopsicologia pc
                JOIN usuario u ON u.id = pc.idusuario
                WHERE pc.idcasopsicologia = ?
                ORDER BY pc.fecharegistro, pc.id
                """, (rs, row) -> {
            try {
                return new PrimerContacto(rs.getLong("id"), rs.getTimestamp("fecharegistro").toInstant(),
                        rs.getString("nombre"), objectMapper.readTree(rs.getString("datos")));
            } catch (JsonProcessingException ex) {
                throw new IllegalStateException("Registro de primer contacto ilegible", ex);
            }
        }, caso.getId());
    }

    /** Persona de la atención vinculada más reciente: es donde Psicología actualiza los datos. */
    private JsonNode personaVigente(List<AtencionAlmaAph> vinculadas) {
        return vinculadas.stream()
                .max(Comparator.comparing(AtencionAlmaAph::getFechaActualizacion).thenComparing(AtencionAlmaAph::getId))
                .map(atencion -> atencion.getDatos().path("persona"))
                .filter(JsonNode::isObject)
                .orElse(null);
    }

    private String correoPersonal(List<AtencionAlmaAph> vinculadas) {
        JsonNode persona = personaVigente(vinculadas);
        String correo = persona == null ? null : persona.path("correoPersonal").asText(null);
        return StringUtils.hasText(correo) ? correo.trim() : null;
    }

    ObjectNode respuesta(CasoPsicologia caso) {
        List<AtencionAlmaAph> vinculadas = atencionesVinculadas(caso);
        List<PrimerContacto> contactos = primerosContactos(caso);
        List<SeguimientoCasoPsicologia> registrados = seguimientos.findByCaso_IdOrderByNumeroAsc(caso.getId());
        JsonNode clinico = contactos.isEmpty() ? objectMapper.createObjectNode() : contactos.getFirst().datos();

        ObjectNode salida = objectMapper.createObjectNode();
        salida.put("numeroCaso", caso.getCodigo());
        salida.put("version", caso.getVersion());
        salida.put("estado", caso.getEstado());
        salida.put("prioridad", caso.getPrioridad());
        JsonNode persona = personaVigente(vinculadas);
        if (persona == null) {
            ObjectNode minima = salida.putObject("persona");
            minima.put("tipoIdentificacion", caso.getTipoIdentificacion().getCodigo());
            minima.put("numeroIdentificacion", caso.getNumeroDocumento());
        } else {
            salida.set("persona", persona.deepCopy());
        }
        salida.put("fechaApertura", caso.getFechaApertura().toString());
        salida.put("profesional", caso.getProfesional() == null ? null : caso.getProfesional().getNombre());
        salida.put("triajeAph", caso.getTriajeAph());
        salida.set("valoracionRiesgo", oNulo(clinico.get("valoracionRiesgo")));
        salida.set("consentimiento", oNulo(clinico.get("consentimiento")));
        JsonNode dimensiones = clinico.get("dimensiones");
        salida.set("dimensiones", dimensiones != null && dimensiones.isArray()
                ? dimensiones.deepCopy() : objectMapper.createArrayNode());
        salida.set("presuntoAgresor", oNulo(clinico.get("presuntoAgresor")));
        salida.set("acuerdos", oNulo(clinico.get("acuerdos")));

        ArrayNode atencionesSalida = salida.putArray("atenciones");
        for (AtencionAlmaAph atencion : vinculadas) {
            ObjectNode item = atencionesSalida.addObject();
            item.put("idAtencion", atencion.getCodigo());
            item.put("fechaCreacion", atencion.getFechaCreacion().toString());
            item.set("canalIngreso", oNulo(atencion.getDatos().get("canalIngreso")));
            item.put("triaje", atencion.getTriaje());
            item.put("estado", atencion.getEstado());
            item.set("motivoConsulta", oNulo(atencion.getDatos().get("motivoConsulta")));
        }
        salida.put("numeroSeguimientos", registrados.size());
        salida.put("proximoControl", caso.getProximoControl() == null ? null : caso.getProximoControl().toString());

        ArrayNode seguimientosSalida = salida.putArray("seguimientos");
        List<ObjectNode> notas = new ArrayList<>();
        for (SeguimientoCasoPsicologia seguimiento : registrados) {
            String id = "SEG-%04d".formatted(seguimiento.getId());
            ObjectNode item = seguimientosSalida.addObject();
            item.put("idSeguimiento", id);
            item.put("numeroSeguimiento", seguimiento.getNumero());
            item.put("tipo", seguimiento.getTipo());
            item.put("fecha", seguimiento.getFecha().toString());
            item.put("nota", seguimiento.getNota());
            item.put("valoracionRiesgo", seguimiento.getValoracionRiesgo());
            item.put("deseaContinuar", seguimiento.isDeseaContinuar());
            item.put("proximoControl", seguimiento.getProximoControl() == null
                    ? null : seguimiento.getProximoControl().toString());
            item.set("recordatorio", recordatorio(seguimiento.getRecordatorioEstado(),
                    seguimiento.getRecordatorioCorreo(), seguimiento.getRecordatorioFechaEnvio()));
            item.put("autor", seguimiento.getAutor().getNombre());
            notas.add(nota("NOTA-" + id, "SEGTO", seguimiento.getNota(), seguimiento.getFecha(),
                    seguimiento.getAutor().getNombre()));
        }

        Set<Long> contencionesVistas = new LinkedHashSet<>();
        for (AtencionAlmaAph atencion : vinculadas) {
            if (atencion.getFechaNota() != null && atencion.getAutorNota() != null) {
                notas.add(nota("NOTA-" + atencion.getId(), "APH", atencion.getDatos().path("notaAph").asText(),
                        atencion.getFechaNota(), atencion.getAutorNota().getNombre()));
            }
            for (ContencionPostCierre contencion
                    : contenciones.findByAtencionIdOrderByFechaRegistroAscIdAsc(atencion.getId())) {
                agregarContencion(notas, contencionesVistas, contencion);
            }
        }
        for (ContencionPostCierre contencion
                : contenciones.findByCasoPsicologiaIdOrderByFechaRegistroAscIdAsc(caso.getId())) {
            agregarContencion(notas, contencionesVistas, contencion);
        }
        for (PrimerContacto contacto : contactos) {
            JsonNode registrada = contacto.datos().path("nota");
            if (registrada.hasNonNull("contenido")) {
                notas.add(nota("NOTA-PC-" + contacto.id(), "PSICO", registrada.path("contenido").asText(),
                        contacto.fecha(), contacto.autor()));
            }
        }
        notas.sort(Comparator.comparing(n -> Instant.parse(n.path("fechaRegistro").asText())));
        salida.putArray("notas").addAll(notas);

        if (caso.getFechaCierre() == null) {
            salida.putNull("cierre");
        } else {
            ObjectNode cierre = salida.putObject("cierre");
            cierre.put("motivo", caso.getMotivoCierre());
            cierre.put("observacion", caso.getObservacionCierre());
            cierre.put("fecha", caso.getFechaCierre().toString());
            cierre.put("autor", caso.getCerradoPor() == null ? null : caso.getCerradoPor().getNombre());
        }
        salida.put("gestionSimultanea", false);
        salida.put("pdfDisponible", "CERRADO".equals(caso.getEstado()));
        salida.put("fechaActualizacion", caso.getFechaActualizacion().toString());
        if (contactos.isEmpty()) {
            salida.putNull("primerContacto");
        } else {
            PrimerContacto primero = contactos.getFirst();
            ObjectNode registro = primero.datos().deepCopy();
            registro.remove("nota");
            registro.put("fechaRegistro", primero.fecha().toString());
            registro.put("autor", primero.autor());
            salida.set("primerContacto", registro);
        }
        return salida;
    }

    private void agregarContencion(List<ObjectNode> notas, Set<Long> vistas, ContencionPostCierre contencion) {
        if (vistas.add(contencion.getId())) {
            notas.add(nota("CON-%04d".formatted(contencion.getId()), "POST_CIERRE", contencion.getNota(),
                    contencion.getFechaRegistro(), contencion.getAutor().getNombre()));
        }
    }

    private ObjectNode nota(String id, String origen, String contenido, Instant fecha, String autor) {
        ObjectNode nota = objectMapper.createObjectNode();
        nota.put("idNota", id);
        nota.put("tipoOrigen", origen);
        nota.put("contenido", contenido);
        nota.put("fechaRegistro", fecha.toString());
        nota.put("autor", autor);
        return nota;
    }

    JsonNode recordatorio(String estado, String correo, Instant fechaEnvio) {
        if (estado == null) {
            return objectMapper.nullNode();
        }
        ObjectNode recordatorio = objectMapper.createObjectNode();
        recordatorio.put("estado", estado);
        recordatorio.put("correo", correo);
        recordatorio.put("fechaEnvio", fechaEnvio == null ? null : fechaEnvio.toString());
        return recordatorio;
    }

    private JsonNode oNulo(JsonNode nodo) {
        return nodo == null ? objectMapper.nullNode() : nodo.deepCopy();
    }
}
