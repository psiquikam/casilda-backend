package co.edu.udea.casilda.dto.response;

import co.edu.udea.casilda.model.entity.ReporteCaso;
import co.edu.udea.casilda.model.enums.TipoReportanteEnum;

import java.time.Instant;
import java.util.Objects;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Lo que Equipo de Atención necesita para atender un reporte. No incluye al presunto agresor ni las
 * evidencias. El contacto solo viaja si la persona pidió que la contactaran.
 */
public record ReporteRecibidoResponse(String codigo, Instant fechaRegistro, String ruta, boolean anonimo,
        boolean porTercero, String personaAfectada, boolean deseaContacto, String correo, String whatsapp,
        String lugar, String descripcionHechos) {

    public static ReporteRecibidoResponse desde(final ReporteCaso r) {
        final boolean tercero = r.getTipoReportante() == TipoReportanteEnum.TERCERO;
        final boolean contacto = Boolean.TRUE.equals(r.getDeseaContacto());
        final String persona = tercero
                ? unir(r.getVictimaPrimerNombre(), r.getVictimaSegundoNombre(), r.getVictimaPrimerApellido(),
                        r.getVictimaSegundoApellido())
                : r.getUsuario() == null ? null : r.getUsuario().getNombre();
        final String lugar = "externo".equalsIgnoreCase(r.getTipoLugar())
                ? r.getLugarDetalleExterno()
                : unir(r.getCampus() == null ? null : r.getCampus().getNombre(), r.getFacultad(), r.getBloque(),
                        r.getEspacio());
        return new ReporteRecibidoResponse(r.getCodigo(), r.getFechaRegistro(),
                r.getRutaActivacion() == null ? null : r.getRutaActivacion().getNombre(), r.getUsuario() == null,
                tercero, persona, contacto, contacto ? r.getContactoCorreo() : null,
                contacto ? r.getContactoWhatsapp() : null, lugar, r.getDescripcionHechos());
    }

    private static String unir(final String... partes) {
        final String texto = Stream.of(partes).filter(Objects::nonNull).map(String::trim).filter(p -> !p.isEmpty())
                .collect(Collectors.joining(" "));
        return texto.isEmpty() ? null : texto;
    }
}
