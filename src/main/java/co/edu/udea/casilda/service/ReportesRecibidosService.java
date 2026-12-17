package co.edu.udea.casilda.service;

import co.edu.udea.casilda.dto.response.ReporteRecibidoResponse;
import co.edu.udea.casilda.model.entity.ReporteCaso;
import co.edu.udea.casilda.repository.ReporteCasoRepository;
import co.edu.udea.casilda.service.uad.UadRadicacionService.ReporteCasoRegistradoEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/** Bandeja de Equipo de Atención con los reportes de «Reportar caso», incluidos los anónimos. */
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
        final Page<ReporteCaso> encontrados = completos == null ? reportes.findAll(pagina)
                : completos ? reportes.findConDatosCompletos(pagina) : reportes.findSinDatosCompletos(pagina);
        return encontrados.map(ReporteRecibidoResponse::desde);
    }

    /** Un reporte con datos completos entra a la Bandeja de reparto. Si falla, el reporte queda guardado. */
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void alRegistrarReporte(final ReporteCasoRegistradoEvent evento) {
        try {
            reportes.findById(evento.reporteCasoId()).ifPresent(this::radicarSiTieneDatos);
        } catch (RuntimeException ex) {
            log.error("No se pudo radicar la solicitud del reporte {}; el reporte quedó guardado",
                    evento.reporteCasoId(), ex);
        }
    }

    void radicarSiTieneDatos(final ReporteCaso reporte) {
        if (reporte.getSolicitud() == null && reporte.tieneDatosCompletos()) {
            reporte.setSolicitud(solicitudes.crearDesdeReporte(reporte));
        }
    }
}
