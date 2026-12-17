package co.edu.udea.casilda.service;

import co.edu.udea.casilda.dto.response.ReporteRecibidoResponse;
import co.edu.udea.casilda.exception.ConflictoEstadoException;
import co.edu.udea.casilda.exception.ResourceNotFoundException;
import co.edu.udea.casilda.model.entity.ReporteCaso;
import co.edu.udea.casilda.repository.ReporteCasoRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Reportes de «Reportar caso» para Equipo de Atención, completos o no, anónimos incluidos. Un reporte no crea
 * solicitud por sí solo: quien lo atiende puede convertirlo en solicitud si trae los datos completos.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class ReportesRecibidosService {

    private static final int TAMANO_MAXIMO = 100;

    private final ReporteCasoRepository reportes;
    private final SolicitudAcompanamientoService solicitudes;

    /** {@code completos}: nulo trae todos; si no, solo los que tienen (o no) los datos completos. */
    @Transactional(readOnly = true)
    public Page<ReporteRecibidoResponse> listar(final Boolean completos, final int page, final int size) {
        final Pageable pagina = PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), TAMANO_MAXIMO),
                Sort.by(Sort.Direction.DESC, "fechaRegistro"));
        final Page<ReporteCaso> encontrados = completos == null ? reportes.findNoRemitidos(pagina)
                : completos ? reportes.findConDatosCompletos(pagina) : reportes.findSinDatosCompletos(pagina);
        return encontrados.map(ReporteRecibidoResponse::desde);
    }

    /**
     * Convierte en solicitud directa de la Bandeja de reparto un reporte con datos completos. Solo la pide una
     * persona de Equipo de Atención; un reporte nunca crea la solicitud por sí solo. Una sola vez por reporte.
     *
     * @return el id de la solicitud creada
     */
    @Transactional
    public Long convertirEnSolicitud(final String codigo) {
        final ReporteCaso reporte = reportes.bloquearPorCodigo(codigo)
                .orElseThrow(() -> new ResourceNotFoundException("Reporte no encontrado: " + codigo));
        if (reporte.getSolicitud() != null) {
            throw new ConflictoEstadoException("Este reporte ya es la solicitud n.º " + reporte.getSolicitud().getId() + ".");
        }
        if (!reporte.tieneDatosCompletos()) {
            throw new ConflictoEstadoException(
                    "El reporte no trae nombre, apellido y documento de la persona: no se puede convertir en solicitud.");
        }
        reporte.setSolicitud(solicitudes.crearDesdeReporte(reporte));
        reportes.save(reporte);
        log.info("Reporte {} convertido en la solicitud {}", codigo, reporte.getSolicitud().getId());
        return reporte.getSolicitud().getId();
    }
}
