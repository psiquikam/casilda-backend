package co.edu.udea.casilda.service;

import co.edu.udea.casilda.dto.request.CompromisoPersonaAtendidaRequest;
import co.edu.udea.casilda.dto.request.CompromisoProfesionalRequest;
import co.edu.udea.casilda.dto.response.CompromisoPersonaAtendidaResponse;
import co.edu.udea.casilda.dto.response.CompromisoProfesionalResponse;
import co.edu.udea.casilda.dto.request.CompromisoNarrativoRequest;
import co.edu.udea.casilda.dto.response.CompromisoNarrativoResponse;
import co.edu.udea.casilda.exception.ResourceNotFoundException;
import co.edu.udea.casilda.model.entity.*;
import co.edu.udea.casilda.repository.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.stream.Collectors;

/**
 * Servicio para gestionar compromisos de persona atendida y compromisos profesionales.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class CompromisoService {

    private final CompromisoPersonaAtendidaRepository compromisoPersonaRepository;
    private final CompromisoProfesionalRepository compromisoProfesionalRepository;
    private final AtencionRepository atencionRepository;
    private final TipoCompromisoRepository tipoCompromisoRepository;
    private final GrupoAtencionRepository grupoAtencionRepository;
    private final GrupoProfesionalRepository grupoProfesionalRepository;
    private final CompromisoNarrativoRepository compromisoNarrativoRepository;

    @Transactional(readOnly = true)
    public List<CompromisoNarrativoResponse> listarNarrativos(Long idAtencion) {
        if (!atencionRepository.existsById(idAtencion)) {
            throw new ResourceNotFoundException("Atención no encontrada con ID: " + idAtencion);
        }
        List<CompromisoNarrativoResponse> resultado = new java.util.ArrayList<>();
        listarCompromisoPersonaPorAtencion(idAtencion).forEach(c ->
                resultado.add(new CompromisoNarrativoResponse(null, "PERSONA", c.getNombreTipoCompromiso(),
                        c.getFechacompromiso(), null, null)));
        listarCompromisoProfesionalPorAtencion(idAtencion).forEach(c ->
                resultado.add(new CompromisoNarrativoResponse(null, "PROFESIONAL", c.getNombreTipoCompromiso(),
                        c.getFechacompromiso(), c.getIdgrupoprofesional(), c.getNombreGrupoProfesional())));
        compromisoNarrativoRepository.findByIdAtencionOrderByFechaCompromisoAsc(idAtencion).forEach(c -> {
            String grupo = c.getIdGrupoProfesional() == null ? null
                    : grupoProfesionalRepository.findById(c.getIdGrupoProfesional())
                            .map(GrupoProfesional::getNombre).orElse(null);
            resultado.add(new CompromisoNarrativoResponse(c.getId(), c.getResponsable(), c.getDescripcion(),
                    c.getFechaCompromiso(), c.getIdGrupoProfesional(), grupo));
        });
        return resultado;
    }

    @Transactional
    public void guardarNarrativos(Long idAtencion, List<CompromisoNarrativoRequest> compromisos) {
        for (CompromisoNarrativoRequest req : compromisos) {
            if (req.getId() == null || req.getFechaCompromiso() == null
                    || req.getDescripcion() == null || req.getDescripcion().isBlank()
                    || !("PERSONA".equals(req.getResponsable()) || "PROFESIONAL".equals(req.getResponsable()))
                    || ("PERSONA".equals(req.getResponsable()) && req.getIdGrupoProfesional() != null)
                    || ("PROFESIONAL".equals(req.getResponsable()) && req.getIdGrupoProfesional() == null)) {
                throw new IllegalArgumentException("El compromiso narrativo no contiene datos válidos.");
            }
            if (req.getIdGrupoProfesional() != null && !grupoProfesionalRepository.existsById(req.getIdGrupoProfesional())) {
                throw new ResourceNotFoundException("Grupo profesional no encontrado.");
            }
            CompromisoNarrativo compromiso = compromisoNarrativoRepository.findById(req.getId())
                    .orElseGet(CompromisoNarrativo::new);
            if (compromiso.getIdAtencion() != null && !compromiso.getIdAtencion().equals(idAtencion)) {
                throw new IllegalArgumentException("El compromiso pertenece a otra atención.");
            }
            compromiso.setId(req.getId());
            compromiso.setIdAtencion(idAtencion);
            compromiso.setResponsable(req.getResponsable());
            compromiso.setDescripcion(req.getDescripcion().trim());
            compromiso.setFechaCompromiso(req.getFechaCompromiso());
            compromiso.setIdGrupoProfesional(req.getIdGrupoProfesional());
            compromisoNarrativoRepository.save(compromiso);
        }
    }

    // ─── Compromisos Persona Atendida ─────────────────────────────────────────

    @Transactional(readOnly = true)
    public List<CompromisoPersonaAtendidaResponse> listarCompromisoPersonaPorAtencion(Long idatencion) {
        log.info("Listando compromisos de persona atendida para atención ID: {}", idatencion);
        return compromisoPersonaRepository.findByIdatencion(idatencion).stream()
            .map(c -> CompromisoPersonaAtendidaResponse.builder()
                .idatencion(c.getIdatencion())
                .fechacompromiso(c.getFechacompromiso())
                .idtipocompromiso(c.getIdtipocompromiso())
                .nombreTipoCompromiso(c.getTipoCompromiso() != null ? c.getTipoCompromiso().getNombre() : null)
                .build())
            .collect(Collectors.toList());
    }

    @Transactional
    public CompromisoPersonaAtendidaResponse crearCompromisoPersona(CompromisoPersonaAtendidaRequest req) {
        log.info("Creando compromiso de persona atendida para atención ID: {}", req.getIdatencion());

        if (!atencionRepository.existsById(req.getIdatencion())) {
            throw new ResourceNotFoundException("Atención no encontrada con ID: " + req.getIdatencion());
        }
        TipoCompromiso tipo = tipoCompromisoRepository.findById(req.getIdtipocompromiso())
            .orElseThrow(() -> new ResourceNotFoundException("Tipo de compromiso no encontrado con ID: " + req.getIdtipocompromiso()));

        CompromisoPersonaAtendida entity = new CompromisoPersonaAtendida();
        entity.setIdatencion(req.getIdatencion());
        entity.setIdtipocompromiso(req.getIdtipocompromiso());
        entity.setFechacompromiso(req.getFechacompromiso());

        CompromisoPersonaAtendida saved = compromisoPersonaRepository.save(entity);
        return CompromisoPersonaAtendidaResponse.builder()
            .idatencion(saved.getIdatencion())
            .fechacompromiso(saved.getFechacompromiso())
            .idtipocompromiso(saved.getIdtipocompromiso())
            .nombreTipoCompromiso(tipo.getNombre())
            .build();
    }

    @Transactional
    public void eliminarCompromisoPersona(Long idatencion, Integer idtipocompromiso) {
        log.info("Eliminando compromiso de persona atendida: atención={}, tipo={}", idatencion, idtipocompromiso);
        CompromisoPersonaAtendidaId id = new CompromisoPersonaAtendidaId(idatencion, idtipocompromiso);
        if (!compromisoPersonaRepository.existsById(id)) {
            throw new ResourceNotFoundException("Compromiso de persona atendida no encontrado");
        }
        compromisoPersonaRepository.deleteById(id);
    }

    // ─── Compromisos Profesional ──────────────────────────────────────────────

    @Transactional(readOnly = true)
    public List<CompromisoProfesionalResponse> listarCompromisoProfesionalPorAtencion(Long idatencion) {
        log.info("Listando compromisos profesionales para atención ID: {}", idatencion);
        return compromisoProfesionalRepository.findByIdatencion(idatencion).stream()
            .map(c -> CompromisoProfesionalResponse.builder()
                .idatencion(c.getIdatencion())
                .fechacompromiso(c.getFechacompromiso())
                .idgrupoprofesional(c.getIdgrupoprofesional())
                .nombreGrupoProfesional(c.getGrupoAtencion() != null ? c.getGrupoAtencion().getNombre() : null)
                .idtipocompromiso(c.getIdtipocompromiso())
                .nombreTipoCompromiso(c.getTipoCompromiso() != null ? c.getTipoCompromiso().getNombre() : null)
                .build())
            .collect(Collectors.toList());
    }

    @Transactional
    public CompromisoProfesionalResponse crearCompromisoProfesional(CompromisoProfesionalRequest req) {
        log.info("Creando compromiso profesional para atención ID: {}", req.getIdatencion());

        if (!atencionRepository.existsById(req.getIdatencion())) {
            throw new ResourceNotFoundException("Atención no encontrada con ID: " + req.getIdatencion());
        }
        TipoCompromiso tipo = tipoCompromisoRepository.findById(req.getIdtipocompromiso())
            .orElseThrow(() -> new ResourceNotFoundException("Tipo de compromiso no encontrado con ID: " + req.getIdtipocompromiso()));
        GrupoAtencion grupo = grupoAtencionRepository.findById(req.getIdgrupoprofesional())
            .orElseThrow(() -> new ResourceNotFoundException("Grupo de atención no encontrado con ID: " + req.getIdgrupoprofesional()));

        CompromisoProfesional entity = new CompromisoProfesional();
        entity.setIdatencion(req.getIdatencion());
        entity.setIdtipocompromiso(req.getIdtipocompromiso());
        entity.setIdgrupoprofesional(req.getIdgrupoprofesional());
        entity.setFechacompromiso(req.getFechacompromiso());

        CompromisoProfesional saved = compromisoProfesionalRepository.save(entity);
        return CompromisoProfesionalResponse.builder()
            .idatencion(saved.getIdatencion())
            .fechacompromiso(saved.getFechacompromiso())
            .idgrupoprofesional(saved.getIdgrupoprofesional())
            .nombreGrupoProfesional(grupo.getNombre())
            .idtipocompromiso(saved.getIdtipocompromiso())
            .nombreTipoCompromiso(tipo.getNombre())
            .build();
    }

    @Transactional
    public void eliminarCompromisoProfesional(Long idatencion, Integer idtipocompromiso) {
        log.info("Eliminando compromiso profesional: atención={}, tipo={}", idatencion, idtipocompromiso);
        CompromisoProfesionalId id = new CompromisoProfesionalId(idatencion, idtipocompromiso);
        if (!compromisoProfesionalRepository.existsById(id)) {
            throw new ResourceNotFoundException("Compromiso profesional no encontrado");
        }
        compromisoProfesionalRepository.deleteById(id);
    }
}
