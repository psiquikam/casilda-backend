package co.edu.udea.casilda.service;

import co.edu.udea.casilda.dto.request.DatosRemitenteRequest;
import co.edu.udea.casilda.dto.request.SolicitudAcompanamientoRequest;
import co.edu.udea.casilda.dto.request.UpdateSolicitudRequest;
import co.edu.udea.casilda.dto.response.SolicitudAcompanamientoResponse;
import co.edu.udea.casilda.exception.FieldValidationException;
import co.edu.udea.casilda.model.entity.MedioSolicitud;
import co.edu.udea.casilda.model.entity.Remision;
import co.edu.udea.casilda.model.entity.SolicitudAtencion;
import co.edu.udea.casilda.model.enums.CanalVirtual;
import co.edu.udea.casilda.model.enums.RelacionReportante;
import co.edu.udea.casilda.model.enums.TipoSolicitud;
import co.edu.udea.casilda.model.enums.VinculoRolReportante;
import co.edu.udea.casilda.service.seguridad.OrigenSolicitudSeguridadService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.util.Comparator;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Campos de la radicación desde SPyB (contrato SPyB, Parte A §2 y Parte B §4): canal y contacto virtual de la
 * solicitud, y vínculo, relaciones y contacto de quien reporta. Todo es aditivo: el Equipo de Atención sigue
 * radicando sin estos campos. Las reglas que solo valen para SPyB dependen del rol de la sesión (D3, D4).
 * El contacto es un dato personal: nunca se escribe en logs ni en mensajes de error.
 */
@Component
@RequiredArgsConstructor
public class CamposSpybSolicitud {

    static final String SOLO_VIRTUAL = "Solo aplica cuando la solicitud llega por medio Virtual.";

    private final OrigenSolicitudSeguridadService origen;
    private final EvidenciaSolicitudService evidencias;

    /** El maestro guarda «Presencial» y «Virtual»; se compara por nombre para no depender del id de cada entorno. */
    static boolean esVirtual(final MedioSolicitud medio) {
        return medio != null && medio.getNombre() != null && "virtual".equalsIgnoreCase(medio.getNombre().trim());
    }

    /** Valida la radicación antes de crear nada. */
    public void validarCreacion(final SolicitudAcompanamientoRequest req, final MedioSolicitud medio) {
        final Map<String, String> errores = new LinkedHashMap<>();
        final boolean spyb = origen.esSesionSpyb();
        validarCanal(req.getCanalVirtual(), req.getContactoVirtualCorreo(), req.getContactoVirtualTelefono(),
                esVirtual(medio), spyb, errores);
        final DatosRemitenteRequest remitente = req.getDatosRemitente();
        if (remitente != null && TipoSolicitud.esIndirecta(req.getTipoSolicitudId())) {
            if (remitente.getCargoId() == null && !StringUtils.hasText(remitente.getVinculoRolInstitucional())) {
                errores.put(spyb ? "datosRemitente.vinculoRolInstitucional" : "datosRemitente.cargoId",
                        "Indique el cargo o el vínculo institucional de quien reporta.");
            }
            if (VinculoRolReportante.OTRO.name().equals(remitente.getVinculoRolInstitucional())
                    && !StringUtils.hasText(remitente.getVinculoRolInstitucionalOtro())) {
                errores.put("datosRemitente.vinculoRolInstitucionalOtro", "Escriba cuál es el vínculo.");
            }
            if (spyb && !StringUtils.hasText(remitente.getCorreo()) && !StringUtils.hasText(remitente.getTelefono())) {
                errores.put("datosRemitente.correo", "Deje al menos un correo o un teléfono de contacto.");
            }
        }
        if (!errores.isEmpty()) {
            throw new FieldValidationException(errores);
        }
    }

    public void aplicarCanal(final SolicitudAtencion solicitud, final SolicitudAcompanamientoRequest req) {
        if (!esVirtual(solicitud.getMedioSolicitud())) {
            return;
        }
        solicitud.setCanalVirtual(StringUtils.hasText(req.getCanalVirtual()) ? CanalVirtual.valueOf(req.getCanalVirtual()) : null);
        solicitud.setContactoVirtualCorreo(texto(req.getContactoVirtualCorreo()));
        solicitud.setContactoVirtualTelefono(texto(req.getContactoVirtualTelefono()));
    }

    public void aplicarRemitente(final Remision remision, final DatosRemitenteRequest datos) {
        final VinculoRolReportante vinculo = StringUtils.hasText(datos.getVinculoRolInstitucional())
                ? VinculoRolReportante.valueOf(datos.getVinculoRolInstitucional()) : null;
        remision.setVinculoRolInstitucional(vinculo);
        remision.setVinculoRolInstitucionalOtro(vinculo == VinculoRolReportante.OTRO
                ? texto(datos.getVinculoRolInstitucionalOtro()) : null);
        final Set<RelacionReportante> relaciones = EnumSet.noneOf(RelacionReportante.class);
        if (datos.getRelacionesConLaSituacion() != null) {
            datos.getRelacionesConLaSituacion().stream().filter(StringUtils::hasText)
                    .map(RelacionReportante::valueOf).forEach(relaciones::add);
        }
        remision.setRelacionesConLaSituacion(relaciones);
        remision.setCorreoRemitente(texto(datos.getCorreo()));
        remision.setTelefonoRemitente(texto(datos.getTelefono()));
    }

    /**
     * Edición (Parte B §4.4): si los campos no vienen se conserva lo guardado; una cadena vacía borra el contacto.
     * Si el medio deja de ser Virtual se limpian los tres. Llamar después de actualizar el medio.
     */
    public void actualizarCanal(final SolicitudAtencion solicitud, final UpdateSolicitudRequest req) {
        final boolean virtual = esVirtual(solicitud.getMedioSolicitud());
        final Map<String, String> errores = new LinkedHashMap<>();
        validarCanal(req.getCanalVirtual(), req.getContactoVirtualCorreo(), req.getContactoVirtualTelefono(),
                virtual, false, errores);
        if (!errores.isEmpty()) {
            throw new FieldValidationException(errores);
        }
        if (!virtual) {
            solicitud.setCanalVirtual(null);
            solicitud.setContactoVirtualCorreo(null);
            solicitud.setContactoVirtualTelefono(null);
            return;
        }
        if (StringUtils.hasText(req.getCanalVirtual())) {
            solicitud.setCanalVirtual(CanalVirtual.valueOf(req.getCanalVirtual()));
        }
        if (req.getContactoVirtualCorreo() != null) {
            solicitud.setContactoVirtualCorreo(texto(req.getContactoVirtualCorreo()));
        }
        if (req.getContactoVirtualTelefono() != null) {
            solicitud.setContactoVirtualTelefono(texto(req.getContactoVirtualTelefono()));
        }
    }

    /** Si la sesión es SPyB, marca la solicitud como radicada desde Seguridad. */
    public void registrarOrigen(final SolicitudAtencion solicitud) {
        origen.registrar(solicitud);
    }

    /** Campos que solo van en el detalle (creación y {@code GET} por id), nunca en listados. */
    public void completarDetalle(final SolicitudAcompanamientoResponse response, final SolicitudAtencion solicitud) {
        response.setCanalVirtual(solicitud.getCanalVirtual() == null ? null : solicitud.getCanalVirtual().name());
        response.setContactoVirtualCorreo(solicitud.getContactoVirtualCorreo());
        response.setContactoVirtualTelefono(solicitud.getContactoVirtualTelefono());
        origen.buscar(solicitud.getId()).ifPresentOrElse(datos -> {
            response.setOrigen("SPYB");
            response.setRegistradaPor(datos.getRegistradaPor().name());
        }, () -> response.setOrigen("EQUIPO_ATENCION"));
        response.setEvidencias(evidencias.listar(solicitud.getId()));
        final Remision remision = solicitud.getRemision();
        if (remision != null) {
            response.setRemitenteVinculoRolInstitucional(remision.getVinculoRolInstitucional() == null ? null
                    : remision.getVinculoRolInstitucional().name());
            response.setRemitenteVinculoRolInstitucionalOtro(remision.getVinculoRolInstitucionalOtro());
            response.setRemitenteRelacionesConLaSituacion(remision.getRelacionesConLaSituacion().stream()
                    .sorted(Comparator.comparingInt(Enum::ordinal)).map(Enum::name).toList());
            response.setRemitenteCorreo(remision.getCorreoRemitente());
            response.setRemitenteTelefono(remision.getTelefonoRemitente());
        }
    }

    private static void validarCanal(final String canal, final String correo, final String telefono,
                                     final boolean virtual, final boolean spyb, final Map<String, String> errores) {
        if (!virtual) {
            for (Map.Entry<String, String> campo : List.of(
                    Map.entry("canalVirtual", canal == null ? "" : canal),
                    Map.entry("contactoVirtualCorreo", correo == null ? "" : correo),
                    Map.entry("contactoVirtualTelefono", telefono == null ? "" : telefono))) {
                if (StringUtils.hasText(campo.getValue())) {
                    errores.put(campo.getKey(), SOLO_VIRTUAL);
                }
            }
            return;
        }
        if (spyb && !StringUtils.hasText(canal)) {
            errores.put("canalVirtual", "Indique si llegó por correo o por WhatsApp.");
        }
    }

    private static String texto(final String valor) {
        return StringUtils.hasText(valor) ? valor.trim() : null;
    }
}
