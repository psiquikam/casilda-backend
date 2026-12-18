package co.edu.udea.casilda.service.seguridad;

import co.edu.udea.casilda.dto.request.seguridad.CrearRegistroSeguridadRequest;
import co.edu.udea.casilda.dto.response.seguridad.EvidenciaSeguridadResponse;
import co.edu.udea.casilda.dto.response.seguridad.ListaSeguridadResponse;
import co.edu.udea.casilda.dto.response.seguridad.RegistroSeguridadCreadoResponse;
import co.edu.udea.casilda.dto.response.seguridad.RegistroSeguridadResponse;
import co.edu.udea.casilda.exception.AccesoDenegadoException;
import co.edu.udea.casilda.exception.FieldValidationException;
import co.edu.udea.casilda.exception.ResourceNotFoundException;
import co.edu.udea.casilda.model.entity.Campus;
import co.edu.udea.casilda.model.entity.TipoIdentificacion;
import co.edu.udea.casilda.model.entity.VinculoUdeA;
import co.edu.udea.casilda.model.entity.seguridad.ActuacionSeguridad;
import co.edu.udea.casilda.model.entity.seguridad.ConsentimientoRutaVioleta;
import co.edu.udea.casilda.model.entity.seguridad.EvidenciaRegistroSeguridad;
import co.edu.udea.casilda.model.entity.seguridad.PersonaRegistroSeguridad;
import co.edu.udea.casilda.model.entity.seguridad.RegistroSeguridad;
import co.edu.udea.casilda.model.enums.seguridad.PerfilSeguridad;
import co.edu.udea.casilda.model.enums.seguridad.AccionEventoSeguridad;
import co.edu.udea.casilda.model.enums.seguridad.CanalRecepcionSeguridad;
import co.edu.udea.casilda.model.enums.seguridad.EstadoRegistroSeguridad;
import co.edu.udea.casilda.model.enums.seguridad.ParticipacionPersonaSeguridad;
import co.edu.udea.casilda.model.enums.seguridad.RespuestaCamaras;
import co.edu.udea.casilda.model.enums.seguridad.RespuestaSiNoNa;
import co.edu.udea.casilda.model.enums.seguridad.RolPersonaReportada;
import co.edu.udea.casilda.model.enums.seguridad.TipoEvidenciaSeguridad;
import co.edu.udea.casilda.model.enums.seguridad.TipoRegistroSeguridad;
import co.edu.udea.casilda.repository.CampusRepository;
import co.edu.udea.casilda.repository.PersonaRepository;
import co.edu.udea.casilda.repository.TipoIdentificacionRepository;
import co.edu.udea.casilda.repository.VinculoUdeARepository;
import co.edu.udea.casilda.repository.seguridad.EvidenciaRegistroSeguridadRepository;
import co.edu.udea.casilda.repository.seguridad.RegistroSeguridadRepository;
import co.edu.udea.casilda.service.ReporteEvidenciaStorageService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.Resource;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Registro y consulta de actuaciones de seguridad (F2). Reglas de visibilidad: analista, coordinación y ADMIN
 * ven todo; la Central solo lo que ella registró. Un registro ajeno responde 404, igual que uno inexistente,
 * para no revelar que existe.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class RegistroSeguridadService {

    static final int MAX_EVIDENCIAS = 5;
    private static final int MAX_PAGINA = 100;
    private static final Duration TOLERANCIA_FUTURO = Duration.ofMinutes(5);
    private static final Set<EstadoRegistroSeguridad> ESTADOS_CON_ADJUNTOS =
            EnumSet.of(EstadoRegistroSeguridad.NUEVO, EstadoRegistroSeguridad.SUBSANACION_REQUERIDA);

    /** Pestañas del listado: el filtro de estados de cada una; TODOS no filtra. */
    private static final Map<String, Set<EstadoRegistroSeguridad>> PESTANAS = Map.of(
            "TODOS", EnumSet.allOf(EstadoRegistroSeguridad.class),
            "NUEVOS", EnumSet.of(EstadoRegistroSeguridad.NUEVO),
            "REVISION", EnumSet.of(EstadoRegistroSeguridad.EN_REVISION, EstadoRegistroSeguridad.SUBSANACION_REQUERIDA),
            "PENDIENTE_VINCULACION", EnumSet.of(EstadoRegistroSeguridad.PENDIENTE_VINCULACION),
            "CERRADOS", EnumSet.of(EstadoRegistroSeguridad.VINCULADO_CASO, EstadoRegistroSeguridad.CASO_SOLICITADO,
                    EstadoRegistroSeguridad.ACTUACION_INDEPENDIENTE, EstadoRegistroSeguridad.CERRADO));

    private final RegistroSeguridadRepository registros;
    private final EvidenciaRegistroSeguridadRepository evidencias;
    private final CampusRepository campusRepository;
    private final TipoIdentificacionRepository tipoIdentificacionRepository;
    private final VinculoUdeARepository vinculoUdeARepository;
    private final PersonaRepository personaRepository;
    private final ConsecutivoSeguridadService consecutivos;
    private final HistorialSeguridadService historial;
    private final SeguridadUsuarioActual usuarioActual;
    private final RegistroSeguridadMapper mapper;
    private final ReporteEvidenciaStorageService almacen;
    private final RevisionRegistroSeguridad revision;

    @Transactional
    public RegistroSeguridadCreadoResponse crear(final CrearRegistroSeguridadRequest req) {
        final SeguridadUsuarioActual.Actor actor = usuarioActual.actual();
        final ErroresCampo errores = new ErroresCampo();
        final Instant ahora = Instant.now();

        final RegistroSeguridad registro = new RegistroSeguridad();
        registro.setTipoRegistro(errores.codigo(TipoRegistroSeguridad.class, req.getTipoRegistroCodigo(),
                "tipoRegistroCodigo", true));
        registro.setCanalRecepcion(errores.codigo(CanalRecepcionSeguridad.class, req.getCanalRecepcionCodigo(),
                "canalRecepcionCodigo", true));
        final RolPersonaReportada rol = errores.codigo(RolPersonaReportada.class, req.getRolPersonaCodigo(),
                "rolPersonaCodigo", true);
        registro.setRolPersona(rol);
        registro.setFechaHoraHechos(errores.fecha(req.getFechaHoraHechos(), "fechaHoraHechos"));
        if (registro.getFechaHoraHechos() != null && registro.getFechaHoraHechos().isAfter(ahora.plus(TOLERANCIA_FUTURO))) {
            errores.agregar("fechaHoraHechos", "La fecha de los hechos no puede ser futura.");
        }
        registro.setCampus(campus(req.getCampusId(), errores));
        registro.setLugarHechos(req.getLugarHechos().trim());
        registro.setDescripcionHechos(req.getDescripcionHechos().trim());
        registro.setCedulaReportante(req.getReportante().getCedula().trim());
        registro.setNombreReportante(req.getReportante().getNombre().trim());
        registro.setCargoReportante(ErroresCampo.texto(req.getReportante().getCargo()));
        registro.setConsentimiento(consentimiento(req.getConsentimientoRutaVioleta(), actor, ahora, errores));
        registro.setObservacionesCentral(ErroresCampo.texto(req.getObservacionesCentral()));
        aplicarActuacion(registro, req.getActuacion(), errores);

        registro.agregarPersona(persona(req.getPersona(), ParticipacionPersonaSeguridad.ATENDIDA, "persona", true, errores));
        agregarContrapartes(registro, rol, req.getContrapartes(), errores);
        errores.lanzarSiHay();

        registro.setEstado(EstadoRegistroSeguridad.NUEVO);
        registro.setOrigen(actor.perfil());
        registro.setFechaReporte(ahora);
        registro.setConsecutivo(consecutivos.siguiente(ConsecutivoSeguridadService.REGISTRO));
        final RegistroSeguridad guardado = registros.save(registro);
        historial.registrar(guardado, actor, AccionEventoSeguridad.CREACION, null,
                "Registro de " + guardado.getTipoRegistro().getNombre().toLowerCase(Locale.ROOT) + ".", null);
        log.info("Registro de seguridad {} creado (id {})", guardado.getConsecutivo(), guardado.getId());

        return RegistroSeguridadCreadoResponse.builder()
                .id(guardado.getId())
                .consecutivo(guardado.getConsecutivo())
                .estado(guardado.getEstado().name())
                .fechaReporte(RegistroSeguridadMapper.local(guardado.getFechaReporte()))
                .mensaje("Actuación de seguridad registrada exitosamente")
                .build();
    }

    @Transactional(readOnly = true)
    public ListaSeguridadResponse<RegistroSeguridadResponse> listar(final String pestana, final boolean propios,
                                                                    final int page, final int size) {
        final SeguridadUsuarioActual.Actor actor = usuarioActual.actual();
        final String clave = StringUtils.hasText(pestana) ? pestana.trim().toUpperCase(Locale.ROOT) : "TODOS";
        final Set<EstadoRegistroSeguridad> estados = PESTANAS.get(clave);
        if (estados == null || page < 0 || size < 1 || size > MAX_PAGINA) {
            throw new FieldValidationException(Map.of("filtros",
                    "Use una pestaña válida (" + String.join(", ", PESTANAS.keySet().stream().sorted().toList())
                            + "), page ≥ 0 y size entre 1 y " + MAX_PAGINA + "."));
        }
        Specification<RegistroSeguridad> filtro = (root, q, cb) -> root.get("estado").in(estados);
        if (propios || !actor.veTodo()) {
            filtro = filtro.and((root, q, cb) -> cb.equal(cb.lower(root.get("createdBy")), actor.email().toLowerCase(Locale.ROOT)));
        }
        final Page<RegistroSeguridad> pagina = registros.findAll(filtro,
                PageRequest.of(page, size, Sort.by(Sort.Order.desc("fechaReporte"), Sort.Order.desc("id"))));
        log.info("Listado de registros de seguridad: pestaña {}, página {}", clave, page);
        return ListaSeguridadResponse.<RegistroSeguridadResponse>builder()
                .items(pagina.getContent().stream().map(mapper::aFicha).toList())
                .total(pagina.getTotalElements())
                .page(page)
                .size(size)
                .build();
    }

    /**
     * Ficha del registro. Cada consulta queda en el historial (datos sensibles) y, si la abre el analista por
     * primera vez, inicia la revisión.
     */
    @Transactional
    public RegistroSeguridadResponse obtener(final Long id) {
        final SeguridadUsuarioActual.Actor actor = usuarioActual.actual();
        final RegistroSeguridad registro = visible(id, actor);
        if (!revision.iniciarSiAplica(registro, actor)) {
            historial.registrar(registro, actor, AccionEventoSeguridad.CONSULTA_FICHA, registro.getEstado(), null, null);
        }
        return mapper.aFicha(registro);
    }

    /**
     * Adjunta archivos al registro. Solo quien lo creó, mientras esté nuevo o en subsanación, y hasta
     * {@value #MAX_EVIDENCIAS} archivos en total. Si algo falla, borra los archivos ya escritos.
     */
    @Transactional
    public List<EvidenciaSeguridadResponse> adjuntar(final Long id, final List<MultipartFile> archivos) {
        final SeguridadUsuarioActual.Actor actor = usuarioActual.actual();
        final RegistroSeguridad registro = visible(id, actor);
        if (actor.perfil() != PerfilSeguridad.ADMIN && !esCreador(registro, actor)) {
            throw new AccesoDenegadoException("Solo quien hizo el registro puede adjuntar archivos.");
        }
        if (!ESTADOS_CON_ADJUNTOS.contains(registro.getEstado())) {
            throw new FieldValidationException(Map.of("archivos",
                    "El registro ya está en gestión; no admite nuevos archivos."));
        }
        final List<MultipartFile> validos = archivos == null ? List.of()
                : archivos.stream().filter(Objects::nonNull).filter(a -> !a.isEmpty()).toList();
        if (validos.isEmpty()) {
            throw new FieldValidationException(Map.of("archivos", "Seleccione al menos un archivo."));
        }
        if (evidencias.countByRegistroId(id) + validos.size() > MAX_EVIDENCIAS) {
            throw new FieldValidationException(Map.of("archivos",
                    "Cada registro admite máximo " + MAX_EVIDENCIAS + " archivos."));
        }
        final List<String> escritos = new ArrayList<>();
        try {
            almacen.validarCantidadYTamanoTotal(validos);
            final List<EvidenciaRegistroSeguridad> nuevas = new ArrayList<>();
            for (MultipartFile archivo : validos) {
                final ReporteEvidenciaStorageService.StoredEvidence guardado = almacen.guardar(archivo);
                escritos.add(guardado.nombreAlmacenado());
                final EvidenciaRegistroSeguridad evidencia = new EvidenciaRegistroSeguridad();
                evidencia.setNombreOriginal(guardado.nombreOriginal());
                evidencia.setNombreAlmacenado(guardado.nombreAlmacenado());
                evidencia.setTipoContenido(guardado.tipoContenido());
                evidencia.setTamanoBytes(guardado.tamanoBytes());
                registro.agregarEvidencia(evidencia);
                nuevas.add(evidencia);
            }
            registros.saveAndFlush(registro);
            historial.registrar(registro, actor, AccionEventoSeguridad.EVIDENCIA_ADJUNTA, registro.getEstado(),
                    "Se adjuntaron " + nuevas.size() + " archivo(s).", null);
            log.info("{} evidencia(s) adjuntas al registro {}", nuevas.size(), registro.getConsecutivo());
            return nuevas.stream().map(mapper::aEvidencia).toList();
        } catch (IllegalArgumentException ex) {
            escritos.forEach(almacen::eliminar);
            throw new FieldValidationException(Map.of("archivos", ex.getMessage()));
        } catch (RuntimeException ex) {
            escritos.forEach(almacen::eliminar);
            throw ex;
        }
    }

    /** Descarga autorizada; deja constancia en el historial. */
    @Transactional
    public Descarga descargar(final Long id, final Long idEvidencia) {
        final SeguridadUsuarioActual.Actor actor = usuarioActual.actual();
        final RegistroSeguridad registro = visible(id, actor);
        final EvidenciaRegistroSeguridad evidencia = evidencias.findByIdAndRegistroId(idEvidencia, id)
                .orElseThrow(() -> new ResourceNotFoundException("Evidencia no encontrada."));
        final Resource recurso;
        try {
            recurso = almacen.cargar(evidencia.getNombreAlmacenado());
        } catch (IllegalArgumentException | java.util.NoSuchElementException ex) {
            throw new ResourceNotFoundException("Evidencia no disponible.");
        }
        historial.registrar(registro, actor, AccionEventoSeguridad.EVIDENCIA_DESCARGADA, registro.getEstado(),
                "Descarga de la evidencia " + evidencia.getId() + ".", null);
        return new Descarga(recurso, evidencia.getNombreOriginal(), evidencia.getTipoContenido());
    }

    public record Descarga(Resource recurso, String nombre, String tipo) {
    }

    RegistroSeguridad visible(final Long id, final SeguridadUsuarioActual.Actor actor) {
        final RegistroSeguridad registro = registros.findWithCampusById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Registro de seguridad no encontrado."));
        if (!actor.veTodo() && !esCreador(registro, actor)) {
            throw new ResourceNotFoundException("Registro de seguridad no encontrado.");
        }
        return registro;
    }

    private static boolean esCreador(final RegistroSeguridad registro, final SeguridadUsuarioActual.Actor actor) {
        return registro.getCreatedBy() != null && registro.getCreatedBy().equalsIgnoreCase(actor.email());
    }

    private Campus campus(final Integer campusId, final ErroresCampo errores) {
        if (campusId == null) {
            return null;
        }
        return campusRepository.findById(campusId).orElseGet(() -> {
            errores.agregar("campusId", "El campus no existe.");
            return null;
        });
    }

    private ConsentimientoRutaVioleta consentimiento(final CrearRegistroSeguridadRequest.Consentimiento req,
                                                     final SeguridadUsuarioActual.Actor actor, final Instant ahora,
                                                     final ErroresCampo errores) {
        final ConsentimientoRutaVioleta c = new ConsentimientoRutaVioleta();
        final boolean lectura = Boolean.TRUE.equals(req.getLecturaConsentimiento());
        final boolean autoriza = Boolean.TRUE.equals(req.getAutorizaActivacionRuta());
        if (autoriza && !lectura) {
            errores.agregar("consentimientoRutaVioleta.autorizaActivacionRuta",
                    "Solo se puede autorizar la Ruta Violeta después de leer el consentimiento.");
        }
        c.setLecturaConsentimiento(lectura);
        c.setAutorizaActivacionRuta(autoriza);
        if (lectura) {
            final Instant fecha = errores.fecha(req.getFechaHora(), "consentimientoRutaVioleta.fechaHora");
            c.setFechaHora(fecha == null ? ahora : fecha);
            final String funcionario = ErroresCampo.texto(req.getFuncionarioLectura());
            c.setFuncionarioLectura(funcionario == null ? actor.nombre() : funcionario);
        }
        return c;
    }

    private void aplicarActuacion(final RegistroSeguridad registro, final CrearRegistroSeguridadRequest.Actuacion req,
                                  final ErroresCampo errores) {
        if (req == null) {
            return;
        }
        final ActuacionSeguridad a = new ActuacionSeguridad();
        a.setDescripcion(ErroresCampo.texto(req.getDescripcion()));
        a.setAcompanamientoPreventivo(errores.codigo(RespuestaSiNoNa.class, req.getAcompanamientoPreventivo(),
                "actuacion.acompanamientoPreventivo", false));
        a.setApoyoAdicional(errores.codigo(RespuestaSiNoNa.class, req.getApoyoAdicional(), "actuacion.apoyoAdicional", false));
        a.setInformoCentral(errores.codigo(RespuestaSiNoNa.class, req.getInformoCentral(), "actuacion.informoCentral", false));
        a.setCamaras(errores.codigo(RespuestaCamaras.class, req.getCamaras(), "actuacion.camaras", false));
        a.setTieneEvidencias(req.getTieneEvidencias());
        final Set<TipoEvidenciaSeguridad> tipos = EnumSet.noneOf(TipoEvidenciaSeguridad.class);
        final List<String> codigos = req.getTiposEvidencia() == null ? List.of() : req.getTiposEvidencia();
        for (String codigo : codigos) {
            final TipoEvidenciaSeguridad tipo = errores.codigo(TipoEvidenciaSeguridad.class, codigo,
                    "actuacion.tiposEvidencia", true);
            if (tipo != null) {
                tipos.add(tipo);
            }
        }
        if (Boolean.TRUE.equals(req.getTieneEvidencias()) && codigos.isEmpty()) {
            errores.agregar("actuacion.tiposEvidencia", "Seleccione al menos un tipo de evidencia.");
        }
        if (!Boolean.TRUE.equals(req.getTieneEvidencias())) {
            tipos.clear();
        }
        registro.setActuacion(a);
        registro.setTiposEvidencia(tipos);
    }

    /**
     * Contrapartes que admite cada rol: si la atendida es la víctima se pregunta por el presunto agresor, y al
     * revés; con otro interviniente, por ambas.
     */
    private void agregarContrapartes(final RegistroSeguridad registro, final RolPersonaReportada rol,
                                     final CrearRegistroSeguridadRequest.Contrapartes req, final ErroresCampo errores) {
        if (req == null || rol == null) {
            return;
        }
        if (req.getVictima() != null) {
            if (rol == RolPersonaReportada.VICTIMA) {
                errores.agregar("contrapartes.victima", "La persona atendida ya es la víctima.");
            } else {
                registro.agregarPersona(contraparte(req.getVictima(), ParticipacionPersonaSeguridad.VICTIMA,
                        "contrapartes.victima", errores));
            }
        }
        if (req.getPresuntoAgresor() != null) {
            if (rol == RolPersonaReportada.PRESUNTO_AGRESOR) {
                errores.agregar("contrapartes.presuntoAgresor", "La persona atendida ya es el presunto agresor.");
            } else {
                registro.agregarPersona(contraparte(req.getPresuntoAgresor(), ParticipacionPersonaSeguridad.PRESUNTO_AGRESOR,
                        "contrapartes.presuntoAgresor", errores));
            }
        }
    }

    /** Los datos de una contraparte solo se guardan si se capturaron (minimización de datos personales). */
    private PersonaRegistroSeguridad contraparte(final CrearRegistroSeguridadRequest.Contraparte req,
                                                 final ParticipacionPersonaSeguridad participacion, final String campo,
                                                 final ErroresCampo errores) {
        final boolean encontrada = Boolean.TRUE.equals(req.getEncontradaEnLugar());
        final boolean capturados = Boolean.TRUE.equals(req.getDatosCapturados());
        if (req.getEncontradaEnLugar() == null) {
            errores.agregar(campo + ".encontradaEnLugar", "Indique si se encontró a la persona en el lugar.");
        }
        if (capturados && !encontrada) {
            errores.agregar(campo + ".datosCapturados", "Solo se capturan datos de una persona encontrada en el lugar.");
        }
        final PersonaRegistroSeguridad p = capturados && req.getPersona() != null
                ? persona(req.getPersona(), participacion, campo + ".persona", false, errores)
                : vacia(participacion);
        p.setEncontradaEnLugar(req.getEncontradaEnLugar());
        p.setDatosCapturados(encontrada ? req.getDatosCapturados() : null);
        return p;
    }

    private static PersonaRegistroSeguridad vacia(final ParticipacionPersonaSeguridad participacion) {
        final PersonaRegistroSeguridad p = new PersonaRegistroSeguridad();
        p.setParticipacion(participacion);
        return p;
    }

    private PersonaRegistroSeguridad persona(final CrearRegistroSeguridadRequest.Persona req,
                                             final ParticipacionPersonaSeguridad participacion, final String campo,
                                             final boolean nombreObligatorio, final ErroresCampo errores) {
        final PersonaRegistroSeguridad p = vacia(participacion);
        p.setNumeroDocumento(ErroresCampo.texto(req.getNumeroDocumento()));
        if ((req.getTipoIdentificacionId() == null) != (p.getNumeroDocumento() == null)) {
            errores.agregar(campo + (req.getTipoIdentificacionId() == null ? ".tipoIdentificacionId" : ".numeroDocumento"),
                    "Indique el tipo y el número de documento, o ninguno.");
        }
        if (req.getTipoIdentificacionId() != null) {
            final TipoIdentificacion tipo = tipoIdentificacionRepository.findById(req.getTipoIdentificacionId()).orElse(null);
            if (tipo == null) {
                errores.agregar(campo + ".tipoIdentificacionId", "El tipo de documento no existe.");
            }
            p.setTipoIdentificacion(tipo);
        }
        if (req.getVinculoUdeAId() != null) {
            final VinculoUdeA vinculo = vinculoUdeARepository.findById(req.getVinculoUdeAId()).orElse(null);
            if (vinculo == null) {
                errores.agregar(campo + ".vinculoUdeAId", "El vínculo con la Universidad no existe.");
            }
            p.setVinculoUdeA(vinculo);
        }
        p.setPrimerNombre(ErroresCampo.texto(req.getPrimerNombre()));
        p.setSegundoNombre(ErroresCampo.texto(req.getSegundoNombre()));
        p.setPrimerApellido(ErroresCampo.texto(req.getPrimerApellido()));
        p.setSegundoApellido(ErroresCampo.texto(req.getSegundoApellido()));
        final String compuesto = Stream.of(p.getPrimerNombre(), p.getSegundoNombre(), p.getPrimerApellido(), p.getSegundoApellido())
                .filter(Objects::nonNull).collect(Collectors.joining(" "));
        final String nombre = ErroresCampo.texto(req.getNombreCompleto());
        p.setNombreCompleto(nombre != null ? nombre : (compuesto.isEmpty() ? null : compuesto));
        if (nombreObligatorio && p.getNombreCompleto() == null) {
            errores.agregar(campo + ".nombreCompleto", "Escriba el nombre de la persona.");
        }
        p.setTelefono(ErroresCampo.texto(req.getTelefono()));
        p.setCorreo(ErroresCampo.texto(req.getCorreo()));
        if (p.getTipoIdentificacion() != null && p.getNumeroDocumento() != null) {
            personaRepository.findByNumeroDocumentoAndTipoIdentificacion_Id(p.getNumeroDocumento(),
                    p.getTipoIdentificacion().getId()).ifPresent(p::setPersona);
        }
        return p;
    }
}
