package co.edu.udea.casilda.service.seguridad;

import co.edu.udea.casilda.dto.request.CorreoSolicitanteRequest;
import co.edu.udea.casilda.dto.request.DatosSolicitanteRequest;
import co.edu.udea.casilda.dto.request.TelefonoSolicitanteRequest;
import co.edu.udea.casilda.dto.request.seguridad.CrearCasoRegistroRequest;
import co.edu.udea.casilda.dto.request.seguridad.ObservacionRequest;
import co.edu.udea.casilda.dto.request.seguridad.VincularCasoRequest;
import co.edu.udea.casilda.dto.response.seguridad.ConteosBandejaResponse;
import co.edu.udea.casilda.dto.response.seguridad.ListaSeguridadResponse;
import co.edu.udea.casilda.dto.response.seguridad.RegistroSeguridadResponse;
import co.edu.udea.casilda.dto.response.seguridad.SugerenciaCasoResponse;
import co.edu.udea.casilda.exception.AccesoDenegadoException;
import co.edu.udea.casilda.exception.ConflictoEstadoException;
import co.edu.udea.casilda.exception.FieldValidationException;
import co.edu.udea.casilda.exception.ResourceNotFoundException;
import co.edu.udea.casilda.model.entity.Caso;
import co.edu.udea.casilda.model.entity.SolicitudAtencion;
import co.edu.udea.casilda.model.entity.seguridad.ObservacionRegistroSeguridad;
import co.edu.udea.casilda.model.entity.seguridad.PersonaRegistroSeguridad;
import co.edu.udea.casilda.model.entity.seguridad.RegistroSeguridad;
import co.edu.udea.casilda.model.enums.TipoCorreoEnum;
import co.edu.udea.casilda.model.enums.TipoTelefonoEnum;
import co.edu.udea.casilda.model.enums.seguridad.AccionEventoSeguridad;
import co.edu.udea.casilda.model.enums.seguridad.EstadoRegistroSeguridad;
import co.edu.udea.casilda.model.enums.seguridad.ParticipacionPersonaSeguridad;
import co.edu.udea.casilda.model.enums.seguridad.PerfilSeguridad;
import co.edu.udea.casilda.model.enums.seguridad.RolPersonaReportada;
import co.edu.udea.casilda.repository.CasoRepository;
import co.edu.udea.casilda.repository.PersonaRepository;
import co.edu.udea.casilda.repository.seguridad.ObservacionRegistroSeguridadRepository;
import co.edu.udea.casilda.repository.seguridad.RegistroSeguridadRepository;
import co.edu.udea.casilda.service.SolicitudAcompanamientoService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.Instant;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Gestión del analista de riesgos sobre los registros (fase F4): bandeja, observaciones, sugerencias de casos y
 * las decisiones de vincular, cerrar como independiente, pedir subsanación o pedir el caso al Equipo de Atención.
 * Las decisiones solo las toma el analista y solo sobre registros abiertos; cada una queda en el historial.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class GestionRegistroSeguridadService {

    private static final Set<EstadoRegistroSeguridad> ABIERTOS = EnumSet.of(EstadoRegistroSeguridad.NUEVO,
            EstadoRegistroSeguridad.EN_REVISION, EstadoRegistroSeguridad.PENDIENTE_VINCULACION);
    private static final Set<PerfilSeguridad> VEN_BANDEJA =
            EnumSet.of(PerfilSeguridad.ANALISTA, PerfilSeguridad.COORDINACION, PerfilSeguridad.ADMIN);
    private static final Set<PerfilSeguridad> OBSERVAN = EnumSet.of(PerfilSeguridad.ANALISTA, PerfilSeguridad.CENTRAL,
            PerfilSeguridad.ADMIN);
    private static final Set<String> PESTANAS_BANDEJA = Set.of("NUEVOS", "REVISION", "PENDIENTE_VINCULACION", "CERRADOS", "TODOS");

    private final RegistroSeguridadService registros;
    private final RegistroSeguridadRepository repository;
    private final ObservacionRegistroSeguridadRepository observaciones;
    private final CasoRepository casoRepository;
    private final PersonaRepository personaRepository;
    private final SolicitudAcompanamientoService solicitudService;
    private final SeguridadUsuarioActual usuarioActual;
    private final HistorialSeguridadService historial;
    private final RevisionRegistroSeguridad revision;
    private final RegistroSeguridadMapper mapper;
    private final co.edu.udea.casilda.repository.seguridad.RemisionSeguridadRepository remisiones;

    @Transactional(readOnly = true)
    public ConteosBandejaResponse conteos() {
        exigir(VEN_BANDEJA, "Solo el analista y la coordinación consultan la bandeja.");
        return ConteosBandejaResponse.builder()
                .nuevos(repository.countByEstadoIn(EnumSet.of(EstadoRegistroSeguridad.NUEVO)))
                .enRevision(repository.countByEstadoIn(EnumSet.of(EstadoRegistroSeguridad.EN_REVISION,
                        EstadoRegistroSeguridad.SUBSANACION_REQUERIDA)))
                .pendienteVinculacion(repository.countByEstadoIn(EnumSet.of(EstadoRegistroSeguridad.PENDIENTE_VINCULACION)))
                .remisiones(remisiones.count())
                .build();
    }

    @Transactional(readOnly = true)
    public ListaSeguridadResponse<RegistroSeguridadResponse> bandeja(final String pestana, final int page, final int size) {
        exigir(VEN_BANDEJA, "Solo el analista y la coordinación consultan la bandeja.");
        final String clave = StringUtils.hasText(pestana) ? pestana.trim().toUpperCase(java.util.Locale.ROOT) : "NUEVOS";
        if (!PESTANAS_BANDEJA.contains(clave)) {
            throw new FieldValidationException(Map.of("pestana",
                    "Use NUEVOS, REVISION, PENDIENTE_VINCULACION, CERRADOS o TODOS. Acompañamientos, cámaras, "
                            + "remisiones y UAD tienen sus propias rutas."));
        }
        return registros.listar(clave, false, page, size);
    }

    /** Casos cuya persona tiene ese documento. La consulta queda en el historial. */
    @Transactional
    public List<SugerenciaCasoResponse> sugerencias(final String numeroDocumento) {
        final SeguridadUsuarioActual.Actor actor = exigir(VEN_BANDEJA, "Solo el analista y la coordinación consultan casos.");
        if (!StringUtils.hasText(numeroDocumento) || numeroDocumento.trim().length() > 50) {
            throw new FieldValidationException(Map.of("numeroDocumento", "Indique un número de documento válido."));
        }
        final String documento = numeroDocumento.trim();
        historial.registrar("CONSULTA-CASOS", actor.nombre(), AccionEventoSeguridad.CONSULTA_SUGERENCIAS,
                "Documento " + documento + ".", null);
        return casoRepository.findByCitaSolicitudAtencionSolicitanteNumeroDocumento(documento).stream()
                .sorted(Comparator.comparing(Caso::getFechaCreacion, Comparator.nullsLast(Comparator.reverseOrder())))
                .map(c -> SugerenciaCasoResponse.builder()
                        .idCaso(c.getId())
                        .codigoCaso(c.getCodigo())
                        .fechaApertura(c.getFechaCreacion())
                        .estado(c.getFechaCierre() != null ? "Cerrado"
                                : c.getEstadoCaso() != null ? c.getEstadoCaso().getNombre() : "Abierto")
                        .build())
                .toList();
    }

    /** Observaciones acumulativas del analista o de la Central (la Central solo en lo que registró). */
    @Transactional
    public RegistroSeguridadResponse observar(final Long id, final ObservacionRequest req) {
        final SeguridadUsuarioActual.Actor actor = exigir(OBSERVAN, "Solo el analista y la Central agregan observaciones.");
        final RegistroSeguridad registro = registros.visible(id, actor);
        final ObservacionRegistroSeguridad observacion = new ObservacionRegistroSeguridad();
        observacion.setRegistro(registro);
        observacion.setOrigen(actor.perfil());
        observacion.setAutor(actor.nombre());
        observacion.setFecha(Instant.now());
        observacion.setTexto(req.getTexto().trim());
        observaciones.save(observacion);
        registro.getObservaciones().add(observacion);
        revision.iniciarSiAplica(registro, actor);
        historial.registrar(registro, actor, AccionEventoSeguridad.OBSERVACION, registro.getEstado(), null, null);
        return mapper.aFicha(registro);
    }

    @Transactional
    public RegistroSeguridadResponse vincular(final Long id, final VincularCasoRequest req) {
        final SeguridadUsuarioActual.Actor actor = analista();
        final RegistroSeguridad registro = abierto(id, actor);
        final Caso caso = casoRepository.findById(req.getIdCaso())
                .orElseThrow(() -> new ResourceNotFoundException("Caso no encontrado."));
        final EstadoRegistroSeguridad anterior = registro.getEstado();
        registro.setCaso(caso);
        decidir(registro, actor, EstadoRegistroSeguridad.VINCULADO_CASO, req.getCriterioJustificacion());
        historial.registrar(registro, actor, AccionEventoSeguridad.VINCULACION_CASO, anterior,
                "Vinculado al caso " + caso.getCodigo() + ".", null);
        log.info("Registro {} vinculado al caso {}", registro.getConsecutivo(), caso.getId());
        return guardar(registro);
    }

    @Transactional
    public RegistroSeguridadResponse declararIndependiente(final Long id, final String motivo) {
        final SeguridadUsuarioActual.Actor actor = analista();
        final RegistroSeguridad registro = abierto(id, actor);
        final EstadoRegistroSeguridad anterior = registro.getEstado();
        decidir(registro, actor, EstadoRegistroSeguridad.ACTUACION_INDEPENDIENTE, motivo);
        historial.registrar(registro, actor, AccionEventoSeguridad.ACTUACION_INDEPENDIENTE, anterior, null, null);
        return guardar(registro);
    }

    /** Devuelve el registro a quien lo hizo para que lo complete; mientras tanto admite nuevos adjuntos. */
    @Transactional
    public RegistroSeguridadResponse solicitarSubsanacion(final Long id, final String motivo) {
        final SeguridadUsuarioActual.Actor actor = analista();
        final RegistroSeguridad registro = abierto(id, actor);
        final EstadoRegistroSeguridad anterior = registro.getEstado();
        registro.setSolicitaSubsanacion(true);
        registro.setMotivoSubsanacion(motivo.trim());
        registro.setFechaSubsanacion(Instant.now());
        registro.setEstado(EstadoRegistroSeguridad.SUBSANACION_REQUERIDA);
        historial.registrar(registro, actor, AccionEventoSeguridad.SUBSANACION_SOLICITADA, anterior, null, null);
        return guardar(registro);
    }

    /**
     * Clasifica el reporte y radica la solicitud en la bandeja del Equipo de Atención (decisión 6): un caso exige
     * una cita atendida, así que lo abre ese equipo. La víctima debe estar identificada con tipo y número de
     * documento; si no existe en CASILDA se crea con los datos y el contacto que capturó Seguridad.
     */
    @Transactional
    public RegistroSeguridadResponse crearCaso(final Long id, final CrearCasoRegistroRequest req) {
        final SeguridadUsuarioActual.Actor actor = analista();
        final RegistroSeguridad registro = abierto(id, actor);
        final Set<String> categorias = new LinkedHashSet<>(req.getCategorias() == null ? List.of() : req.getCategorias());
        if (Boolean.TRUE.equals(req.getEsVbg()) && categorias.isEmpty()) {
            throw new FieldValidationException(Map.of("categorias", "Elija al menos una categoría de violencia."));
        }
        final PersonaRegistroSeguridad victima = registro.persona(registro.getRolPersona() == RolPersonaReportada.VICTIMA
                        ? ParticipacionPersonaSeguridad.ATENDIDA : ParticipacionPersonaSeguridad.VICTIMA)
                .orElse(null);
        final DatosSolicitanteRequest datosVictima = datosVictima(victima);
        final PersonaRegistroSeguridad agresor = registro.persona(registro.getRolPersona() == RolPersonaReportada.PRESUNTO_AGRESOR
                ? ParticipacionPersonaSeguridad.ATENDIDA : ParticipacionPersonaSeguridad.PRESUNTO_AGRESOR).orElse(null);

        final SolicitudAtencion solicitud = solicitudService.crearDesdeSeguridad(datosVictima,
                "Remitida por Seguridad a Personas y Bienes (" + registro.getConsecutivo() + "). "
                        + registro.getDescripcionHechos(),
                registro.getLugarHechos(),
                agresor == null ? null : agresor.getNumeroDocumento(),
                agresor == null ? null : agresor.getNombreCompleto());

        final EstadoRegistroSeguridad anterior = registro.getEstado();
        registro.setEsVbg(req.getEsVbg());
        registro.getCategoriasVbg().clear();
        if (Boolean.TRUE.equals(req.getEsVbg())) {
            registro.getCategoriasVbg().addAll(categorias);
        }
        registro.setSolicitudAtencion(solicitud);
        decidir(registro, actor, EstadoRegistroSeguridad.CASO_SOLICITADO,
                "Caso solicitado al Equipo de Atención (SOL-" + solicitud.getId() + ").");
        historial.registrar(registro, actor, AccionEventoSeguridad.CASO_SOLICITADO, anterior,
                "Solicitud SOL-" + solicitud.getId() + " radicada al Equipo de Atención.",
                Map.of("esVbg", req.getEsVbg(), "categorias", List.copyOf(registro.getCategoriasVbg())));
        log.info("Registro {} remitido al Equipo de Atención como solicitud {}", registro.getConsecutivo(), solicitud.getId());
        return guardar(registro);
    }

    private DatosSolicitanteRequest datosVictima(final PersonaRegistroSeguridad victima) {
        if (victima == null || victima.getTipoIdentificacion() == null || victima.getNumeroDocumento() == null) {
            throw new FieldValidationException(Map.of("victima",
                    "Para pedir el caso, la víctima debe estar identificada con tipo y número de documento."));
        }
        final boolean existe = victima.getPersona() != null
                || personaRepository.findByNumeroDocumento(victima.getNumeroDocumento()).isPresent();
        if (!existe && (victima.getPrimerNombre() == null || victima.getPrimerApellido() == null)) {
            throw new FieldValidationException(Map.of("victima",
                    "Para pedir el caso, registre el primer nombre y el primer apellido de la víctima."));
        }
        final DatosSolicitanteRequest datos = new DatosSolicitanteRequest();
        datos.setPrimerNombre(victima.getPrimerNombre());
        datos.setSegundoNombre(victima.getSegundoNombre());
        datos.setPrimerApellido(victima.getPrimerApellido());
        datos.setSegundoApellido(victima.getSegundoApellido());
        datos.setTipoDocumentoId(victima.getTipoIdentificacion().getId());
        datos.setNumeroDocumento(victima.getNumeroDocumento());
        datos.setVinculoUniversidadId(victima.getVinculoUdeA() == null ? null : victima.getVinculoUdeA().getId());
        if (victima.getCorreo() != null) {
            datos.getCorreos().add(new CorreoSolicitanteRequest(TipoCorreoEnum.PERSONAL.getId(), victima.getCorreo()));
        }
        if (victima.getTelefono() != null) {
            datos.getTelefonos().add(new TelefonoSolicitanteRequest(TipoTelefonoEnum.CELULAR.getId(), victima.getTelefono()));
        }
        return datos;
    }

    private void decidir(final RegistroSeguridad registro, final SeguridadUsuarioActual.Actor actor,
                         final EstadoRegistroSeguridad estado, final String criterio) {
        registro.setCriterioVinculacion(criterio.trim());
        registro.setFechaVinculacion(Instant.now());
        registro.setUsuarioVinculacion(actor.nombre());
        registro.setEstado(estado);
    }

    private RegistroSeguridadResponse guardar(final RegistroSeguridad registro) {
        return mapper.aFicha(repository.saveAndFlush(registro));
    }

    private RegistroSeguridad abierto(final Long id, final SeguridadUsuarioActual.Actor actor) {
        final RegistroSeguridad registro = registros.visible(id, actor);
        if (!ABIERTOS.contains(registro.getEstado())) {
            throw new ConflictoEstadoException("El registro está en estado " + registro.getEstado().getNombre()
                    + " y ya no admite esta decisión.");
        }
        return registro;
    }

    private SeguridadUsuarioActual.Actor analista() {
        return exigir(EnumSet.of(PerfilSeguridad.ANALISTA, PerfilSeguridad.ADMIN), "Solo el analista de riesgos toma esta decisión.");
    }

    private SeguridadUsuarioActual.Actor exigir(final Set<PerfilSeguridad> perfiles, final String mensaje) {
        final SeguridadUsuarioActual.Actor actor = usuarioActual.actual();
        if (!perfiles.contains(actor.perfil())) {
            throw new AccesoDenegadoException(mensaje);
        }
        return actor;
    }
}
