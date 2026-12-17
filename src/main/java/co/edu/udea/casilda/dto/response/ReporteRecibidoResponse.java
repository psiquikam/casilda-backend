package co.edu.udea.casilda.dto.response;

import co.edu.udea.casilda.model.entity.ReporteCaso;
import co.edu.udea.casilda.model.enums.TipoReportanteEnum;

import java.time.Instant;
import java.util.Objects;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Lo que Equipo de Atención necesita para atender un reporte. No incluye al presunto agresor ni las
 * evidencias. El contacto solo viaja si la persona pidió que la contactaran. {@code solicitudId} es la
 * solicitud que el reporte radicó en la Bandeja de reparto, si la hay.
 */
public record ReporteRecibidoResponse(String codigo, Instant fechaRegistro, String ruta, boolean anonimo,
        boolean porTercero, String personaAfectada, boolean deseaContacto, String correo, String whatsapp,
        String lugar, String descripcionHechos, boolean datosCompletos, String documento, Long solicitudId,
        String otraRuta) {

    public static ReporteRecibidoResponse desde(final ReporteCaso r) {
        final boolean tercero = r.getTipoReportante() == TipoReportanteEnum.TERCERO;
        final boolean contacto = Boolean.TRUE.equals(r.getDeseaContacto());
        final String victima = unir(r.getVictimaPrimerNombre(), r.getVictimaSegundoNombre(),
                r.getVictimaPrimerApellido(), r.getVictimaSegundoApellido());
        final String persona = victima != null || tercero || r.getUsuario() == null
                ? victima : r.getUsuario().getNombre();
        final boolean completos = r.tieneDatosCompletos();
        return new ReporteRecibidoResponse(r.getCodigo(), r.getFechaRegistro(),
                r.getRutaActivacion() == null ? null : r.getRutaActivacion().getNombre(), r.getUsuario() == null,
                tercero, persona, contacto, contacto ? r.getContactoCorreo() : null,
                contacto ? r.getContactoWhatsapp() : null, lugar(r), r.getDescripcionHechos(), completos,
                completos ? r.getTipoDocumento().getCodigo() + " " + r.getNumeroDocumento() : null,
                r.getSolicitud() == null ? null : r.getSolicitud().getId(), r.getOtraRuta());
    }

    /** Lugar de los hechos en una sola línea. */
    public static String lugar(final ReporteCaso r) {
        return "externo".equalsIgnoreCase(r.getTipoLugar())
                ? r.getLugarDetalleExterno()
                : unir(r.getCampus() == null ? null : r.getCampus().getNombre(), r.getFacultad(), r.getBloque(),
                        r.getEspacio());
    }

    private static String unir(final String... partes) {
        final String texto = Stream.of(partes).filter(Objects::nonNull).map(String::trim).filter(p -> !p.isEmpty())
                .collect(Collectors.joining(" "));
        return texto.isEmpty() ? null : texto;
    }
}
