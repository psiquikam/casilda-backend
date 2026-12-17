package co.edu.udea.casilda.service;

import co.edu.udea.casilda.model.entity.ReporteCaso;
import co.edu.udea.casilda.repository.ReporteCasoRepository;
import co.edu.udea.casilda.service.uad.UadRadicacionService.ReporteCasoRegistradoEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Lleva un reporte de «Reportar caso» con ruta Línea Alma a la bandeja de APH. Corre después del commit del reporte y, si algo
 * falla, solo queda en el log: el reporte ya está guardado y sigue visible en la Bandeja de reparto.
 * Las demás rutas no tienen módulo receptor; todo reporte llega a «Reportes» de Equipo de Atención.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class ReporteAModulosService {

    public static final String RUTA_LINEA_ALMA = "LINEA_ALMA";

    private final ReporteCasoRepository reportes;
    private final BandejaAphService bandejaAph;

    @Order(100)
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void alRegistrarReporte(final ReporteCasoRegistradoEvent evento) {
        try {
            reportes.findById(evento.reporteCasoId()).ifPresent(this::remitirSegunRuta);
        } catch (RuntimeException ex) {
            log.error("No se pudo llevar el reporte {} al módulo de su ruta; el reporte quedó guardado",
                    evento.reporteCasoId(), ex);
        }
    }

    void remitirSegunRuta(final ReporteCaso reporte) {
        final String ruta = reporte.getRutaActivacion() == null ? null : reporte.getRutaActivacion().getCodigo();
        if (RUTA_LINEA_ALMA.equalsIgnoreCase(ruta)) {
            bandejaAph.recibirDeReporte(reporte);
        }
    }
}
