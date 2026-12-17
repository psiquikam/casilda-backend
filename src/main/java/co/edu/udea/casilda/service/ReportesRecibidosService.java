package co.edu.udea.casilda.service;

import co.edu.udea.casilda.dto.response.ReporteRecibidoResponse;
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
 * Reportes de «Reportar caso» para Equipo de Atención, completos o no, anónimos incluidos. Solo se consultan:
 * un reporte no crea solicitud ni caso.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class ReportesRecibidosService {

    private static final int TAMANO_MAXIMO = 100;

    private final ReporteCasoRepository reportes;

    /** {@code completos}: nulo trae todos; si no, solo los que tienen (o no) los datos completos. */
    @Transactional(readOnly = true)
    public Page<ReporteRecibidoResponse> listar(final Boolean completos, final int page, final int size) {
        final Pageable pagina = PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), TAMANO_MAXIMO),
                Sort.by(Sort.Direction.DESC, "fechaRegistro"));
        final Page<ReporteCaso> encontrados = completos == null ? reportes.findAll(pagina)
                : completos ? reportes.findConDatosCompletos(pagina) : reportes.findSinDatosCompletos(pagina);
        return encontrados.map(ReporteRecibidoResponse::desde);
    }
}
