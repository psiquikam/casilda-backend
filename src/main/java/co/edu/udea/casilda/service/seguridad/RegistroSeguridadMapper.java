package co.edu.udea.casilda.service.seguridad;

import co.edu.udea.casilda.dto.response.seguridad.EvidenciaSeguridadResponse;
import co.edu.udea.casilda.dto.response.seguridad.PersonaSeguridadResponse;
import co.edu.udea.casilda.dto.response.seguridad.RegistroSeguridadResponse;
import co.edu.udea.casilda.model.entity.seguridad.ActuacionSeguridad;
import co.edu.udea.casilda.model.entity.seguridad.ConsentimientoRutaVioleta;
import co.edu.udea.casilda.model.entity.seguridad.EvidenciaRegistroSeguridad;
import co.edu.udea.casilda.model.entity.seguridad.PersonaRegistroSeguridad;
import co.edu.udea.casilda.model.entity.seguridad.RegistroSeguridad;
import co.edu.udea.casilda.model.enums.seguridad.CatalogoSeguridad;
import co.edu.udea.casilda.model.enums.seguridad.ParticipacionPersonaSeguridad;
import co.edu.udea.casilda.model.entity.Caso;
import co.edu.udea.casilda.repository.CasoRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.Comparator;
import java.util.List;

/**
 * Convierte un {@link RegistroSeguridad} en la ficha que consume el front. Debe llamarse dentro de una
 * transacción: recorre relaciones perezosas.
 */
@Component
@RequiredArgsConstructor
public class RegistroSeguridadMapper {

    static final ZoneId BOGOTA = ZoneId.of("America/Bogota");

    private final CasoRepository casoRepository;

    public RegistroSeguridadResponse aFicha(final RegistroSeguridad r) {
        final List<EvidenciaSeguridadResponse> evidencias = r.getEvidencias().stream().map(this::aEvidencia).toList();
        final Caso caso = casoDe(r);
        return RegistroSeguridadResponse.builder()
                .id(r.getId())
                .consecutivo(r.getConsecutivo())
                .version(r.getVersion())
                .tipoRegistro(codigo(r.getTipoRegistro()))
                .tipoRegistroNombre(nombre(r.getTipoRegistro()))
                .canalRecepcion(codigo(r.getCanalRecepcion()))
                .canalRecepcionNombre(nombre(r.getCanalRecepcion()))
                .estado(codigo(r.getEstado()))
                .estadoNombre(nombre(r.getEstado()))
                .origen(codigo(r.getOrigen()))
                .fechaReporte(local(r.getFechaReporte()))
                .fechaHoraHechos(local(r.getFechaHoraHechos()))
                .campusId(r.getCampus() == null ? null : r.getCampus().getId())
                .campusNombre(r.getCampus() == null ? null : r.getCampus().getNombre())
                .lugarHechos(r.getLugarHechos())
                .descripcionHechos(r.getDescripcionHechos())
                .rolPersona(codigo(r.getRolPersona()))
                .rolPersonaNombre(nombre(r.getRolPersona()))
                .persona(r.persona(ParticipacionPersonaSeguridad.ATENDIDA).map(this::aPersona).orElse(null))
                .reportante(RegistroSeguridadResponse.Reportante.builder()
                        .cedula(r.getCedulaReportante())
                        .nombre(r.getNombreReportante())
                        .cargo(r.getCargoReportante())
                        .build())
                .consentimientoRutaVioleta(aConsentimiento(r.getConsentimiento()))
                .contrapartes(aContrapartes(r))
                .actuacion(aActuacion(r, evidencias))
                .evidencias(evidencias)
                .observacionesCentral(r.getObservacionesCentral())
                .observaciones(r.getObservaciones().stream().map(o -> RegistroSeguridadResponse.Observacion.builder()
                        .id(o.getId())
                        .fecha(local(o.getFecha()))
                        .autor(o.getAutor())
                        .origen(o.getOrigen().name())
                        .texto(o.getTexto())
                        .build()).toList())
                .clasificacionVbg(r.getEsVbg() == null ? null : RegistroSeguridadResponse.ClasificacionVbg.builder()
                        .esVbg(r.getEsVbg())
                        .categorias(List.copyOf(r.getCategoriasVbg()))
                        .build())
                .idCaso(caso == null ? null : caso.getId())
                .codigoCaso(caso == null ? null : caso.getCodigo())
                .criterioVinculacion(r.getCriterioVinculacion())
                .fechaVinculacion(local(r.getFechaVinculacion()))
                .usuarioVinculacion(r.getUsuarioVinculacion())
                .idSolicitud(r.getSolicitudAtencion() == null ? null : r.getSolicitudAtencion().getId())
                .codigoSolicitud(r.getSolicitudAtencion() == null ? null : "SOL-" + r.getSolicitudAtencion().getId())
                .solicitaSubsanacion(r.isSolicitaSubsanacion())
                .motivoSubsanacion(r.getMotivoSubsanacion())
                .fechaSubsanacion(local(r.getFechaSubsanacion()))
                .fechaCreacion(local(r.getCreatedAt()))
                .usuarioCreacion(r.getCreatedBy())
                .fechaModificacion(local(r.getModifiedAt()))
                .usuarioModificacion(r.getModifiedBy())
                .build();
    }

    public EvidenciaSeguridadResponse aEvidencia(final EvidenciaRegistroSeguridad e) {
        return EvidenciaSeguridadResponse.builder()
                .id(e.getId())
                .nombre(e.getNombreOriginal())
                .tamano(e.getTamanoBytes())
                .tipo(e.getTipoContenido())
                .build();
    }

    /** Caso vinculado o, si se pidió al Equipo de Atención, el que ese equipo abrió desde la solicitud. */
    private Caso casoDe(final RegistroSeguridad r) {
        if (r.getCaso() != null || r.getSolicitudAtencion() == null) {
            return r.getCaso();
        }
        return casoRepository.findFirstByCitaSolicitudAtencionIdOrderByFechaCreacionAsc(r.getSolicitudAtencion().getId())
                .orElse(null);
    }

    static OffsetDateTime local(final Instant instante) {
        return instante == null ? null : instante.atZone(BOGOTA).toOffsetDateTime();
    }

    private PersonaSeguridadResponse aPersona(final PersonaRegistroSeguridad p) {
        return PersonaSeguridadResponse.builder()
                .tipoIdentificacionId(p.getTipoIdentificacion() == null ? null : p.getTipoIdentificacion().getId())
                .tipoIdentificacionNombre(p.getTipoIdentificacion() == null ? null : p.getTipoIdentificacion().getNombre())
                .numeroDocumento(p.getNumeroDocumento())
                .primerNombre(p.getPrimerNombre())
                .segundoNombre(p.getSegundoNombre())
                .primerApellido(p.getPrimerApellido())
                .segundoApellido(p.getSegundoApellido())
                .nombreCompleto(p.getNombreCompleto())
                .telefono(p.getTelefono())
                .correo(p.getCorreo())
                .vinculoUdeAId(p.getVinculoUdeA() == null ? null : p.getVinculoUdeA().getId())
                .vinculoUdeANombre(p.getVinculoUdeA() == null ? null : p.getVinculoUdeA().getNombre())
                .registradaEnCasilda(p.getPersona() != null)
                .build();
    }

    private RegistroSeguridadResponse.Consentimiento aConsentimiento(final ConsentimientoRutaVioleta c) {
        if (c == null) {
            return RegistroSeguridadResponse.Consentimiento.builder().build();
        }
        return RegistroSeguridadResponse.Consentimiento.builder()
                .lecturaConsentimiento(c.isLecturaConsentimiento())
                .autorizaActivacionRuta(c.isAutorizaActivacionRuta())
                .funcionarioLectura(c.getFuncionarioLectura())
                .fechaHora(local(c.getFechaHora()))
                .build();
    }

    private RegistroSeguridadResponse.Contrapartes aContrapartes(final RegistroSeguridad r) {
        final RegistroSeguridadResponse.Contraparte victima =
                r.persona(ParticipacionPersonaSeguridad.VICTIMA).map(this::aContraparte).orElse(null);
        final RegistroSeguridadResponse.Contraparte agresor =
                r.persona(ParticipacionPersonaSeguridad.PRESUNTO_AGRESOR).map(this::aContraparte).orElse(null);
        if (victima == null && agresor == null) {
            return null;
        }
        return RegistroSeguridadResponse.Contrapartes.builder().victima(victima).presuntoAgresor(agresor).build();
    }

    private RegistroSeguridadResponse.Contraparte aContraparte(final PersonaRegistroSeguridad p) {
        final boolean conDatos = Boolean.TRUE.equals(p.getDatosCapturados());
        return RegistroSeguridadResponse.Contraparte.builder()
                .encontradaEnLugar(p.getEncontradaEnLugar())
                .datosCapturados(p.getDatosCapturados())
                .persona(conDatos ? aPersona(p) : null)
                .build();
    }

    private RegistroSeguridadResponse.Actuacion aActuacion(final RegistroSeguridad r,
                                                          final List<EvidenciaSeguridadResponse> evidencias) {
        final ActuacionSeguridad a = r.getActuacion();
        if (a == null) {
            return null;
        }
        return RegistroSeguridadResponse.Actuacion.builder()
                .descripcion(a.getDescripcion())
                .acompanamientoPreventivo(codigo(a.getAcompanamientoPreventivo()))
                .apoyoAdicional(codigo(a.getApoyoAdicional()))
                .informoCentral(codigo(a.getInformoCentral()))
                .tieneEvidencias(a.getTieneEvidencias())
                .tiposEvidencia(r.getTiposEvidencia().stream()
                        .sorted(Comparator.comparingInt(Enum::ordinal)).map(Enum::name).toList())
                .camaras(codigo(a.getCamaras()))
                .archivos(evidencias.stream().map(EvidenciaSeguridadResponse::getNombre).toList())
                .build();
    }

    private static String codigo(final CatalogoSeguridad valor) {
        return valor == null ? null : valor.name();
    }

    private static String nombre(final CatalogoSeguridad valor) {
        return valor == null ? null : valor.getNombre();
    }
}
