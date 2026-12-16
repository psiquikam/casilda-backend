package co.edu.udea.casilda.service;

import co.edu.udea.casilda.dto.response.ReporteRecibidoResponse;
import co.edu.udea.casilda.repository.ReporteCasoRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Bandeja de Equipo de Atención con los reportes de «Reportar caso», incluidos los anónimos. */
@Service
@RequiredArgsConstructor
public class ReportesRecibidosService {

    private static final int TAMANO_MAXIMO = 100;

    private final ReporteCasoRepository reportes;

    @Transactional(readOnly = true)
    public Page<ReporteRecibidoResponse> listar(final int page, final int size) {
        return reportes.findAll(PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), TAMANO_MAXIMO),
                        Sort.by(Sort.Direction.DESC, "fechaRegistro")))
                .map(ReporteRecibidoResponse::desde);
    }
}
