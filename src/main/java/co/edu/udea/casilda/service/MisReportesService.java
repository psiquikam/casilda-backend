package co.edu.udea.casilda.service;

import co.edu.udea.casilda.dto.response.MiReporteResponse;
import co.edu.udea.casilda.exception.ResourceNotFoundException;
import co.edu.udea.casilda.model.entity.ReporteCaso;
import co.edu.udea.casilda.model.enums.EstadoReporteRutaEnum;
import co.edu.udea.casilda.repository.ReporteCasoRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * HU-04: «Consultar caso». La persona autenticada ve solo los reportes que ella hizo; uno ajeno o inexistente
 * responde igual (404), para no revelar que existe. Los reportes hechos sin sesión no tienen dueño y no aparecen.
 */
@Service
@RequiredArgsConstructor
public class MisReportesService {

    static final int TAMANO_MAXIMO = 50;
    private static final int LARGO_RESUMEN = 140;

    private final ReporteCasoRepository reportes;

    @Transactional(readOnly = true)
    public Page<MiReporteResponse> listar(final int page, final int size) {
        final String correo = correoAutenticado();
        final PageRequest pagina = PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), TAMANO_MAXIMO),
                Sort.by(Sort.Order.desc("fechaRegistro"), Sort.Order.desc("id")));
        return reportes.findByUsuarioEmailIgnoreCase(correo, pagina).map(r -> resumen(r));
    }

    @Transactional(readOnly = true)
    public MiReporteResponse obtener(final String codigo) {
        final String correo = correoAutenticado();
        final ReporteCaso reporte = reportes.findByCodigoAndUsuarioEmailIgnoreCase(codigo == null ? "" : codigo.trim(), correo)
                .orElseThrow(() -> new ResourceNotFoundException("Reporte no encontrado."));
        final MiReporteResponse base = resumen(reporte);
        base.setDescripcionHechos(reporte.getDescripcionHechos());
        base.setLugar(lugar(reporte));
        base.setEvidencias(reporte.getEvidencias().stream()
                .map(e -> MiReporteResponse.Evidencia.builder().nombre(e.getNombreOriginal()).tamano(e.getTamanoBytes()).build())
                .toList());
        return base;
    }

    private MiReporteResponse resumen(final ReporteCaso r) {
        final String descripcion = r.getDescripcionHechos() == null ? "" : r.getDescripcionHechos().trim();
        final EstadoReporteRutaEnum estado = r.getEstadoRuta();
        return MiReporteResponse.builder()
                .codigo(r.getCodigo())
                .fechaRegistro(r.getFechaRegistro())
                .estado(estado == null ? null : estado.name())
                .estadoEtiqueta(estado == EstadoReporteRutaEnum.ACTIVA ? "Ruta activada" : "Recibido, en revisión")
                .rutaActivacion(r.getRutaActivacion() == null ? null : r.getRutaActivacion().getNombre())
                .resumen(descripcion.length() <= LARGO_RESUMEN ? descripcion : descripcion.substring(0, LARGO_RESUMEN).trim() + "…")
                .cantidadEvidencias(r.getEvidencias().size())
                .build();
    }

    private static String lugar(final ReporteCaso r) {
        if ("externo".equals(r.getTipoLugar())) {
            return r.getLugarDetalleExterno();
        }
        final String texto = Stream.of(
                        r.getCampus() == null ? null : r.getCampus().getNombre(), r.getFacultad(), r.getBloque(), r.getEspacio())
                .filter(Objects::nonNull).filter(s -> !s.isBlank()).collect(Collectors.joining(", "));
        return texto.isBlank() ? null : texto;
    }

    private static String correoAutenticado() {
        final Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || "anonymousUser".equals(auth.getPrincipal())) {
            throw new ResourceNotFoundException("Reporte no encontrado.");
        }
        return auth.getName();
    }
}
