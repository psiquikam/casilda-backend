package co.edu.udea.casilda.service;

import co.edu.udea.casilda.model.entity.ReporteCaso;
import co.edu.udea.casilda.model.entity.seguridad.SolicitudSeguridad;
import co.edu.udea.casilda.model.enums.seguridad.AccionEventoSeguridad;
import co.edu.udea.casilda.model.enums.seguridad.PerfilSeguridad;
import co.edu.udea.casilda.repository.ReporteCasoRepository;
import co.edu.udea.casilda.repository.seguridad.SolicitudSeguridadRepository;
import co.edu.udea.casilda.service.seguridad.HistorialSeguridadService;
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
 * Lleva un reporte de «Reportar caso» al módulo que la persona eligió como ruta: Línea Alma (bandeja de APH) o
 * Seguridad a personas y bienes (bandeja de solicitudes). Corre después del commit del reporte y, si algo
 * falla, solo queda en el log: el reporte ya está guardado y sigue visible en la Bandeja de reparto.
 * Las demás rutas (URC, defensa técnica, amenaza, protección) no tienen módulo receptor.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class ReporteAModulosService {

    public static final String RUTA_LINEA_ALMA = "LINEA_ALMA";
    public static final String RUTA_SEGURIDAD = "SEGURIDAD_PERSONAS_BIENES";

    private final ReporteCasoRepository reportes;
    private final ReportesRecibidosService reportesRecibidos;
    private final BandejaAphService bandejaAph;
    private final SolicitudSeguridadRepository solicitudesSeguridad;
    private final HistorialSeguridadService historial;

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
        } else if (RUTA_SEGURIDAD.equalsIgnoreCase(ruta)) {
            enviarASeguridad(reporte);
        }
    }

    /** La solicitud que ya radica Equipo de Atención se marca también como recibida por SPyB. */
    private void enviarASeguridad(final ReporteCaso reporte) {
        reportesRecibidos.radicarSiTieneDatos(reporte);
        if (reporte.getSolicitud() == null
                || solicitudesSeguridad.findBySolicitudId(reporte.getSolicitud().getId()).isPresent()) {
            return;
        }
        final SolicitudSeguridad datos = new SolicitudSeguridad();
        datos.setSolicitud(reporte.getSolicitud());
        datos.setRegistradaPor(PerfilSeguridad.REPORTE);
        datos.setNombreRegistro("Reporte " + reporte.getCodigo());
        solicitudesSeguridad.save(datos);
        historial.registrar("SOL-" + reporte.getSolicitud().getId(), datos.getNombreRegistro(),
                AccionEventoSeguridad.SOLICITUD_RADICADA,
                "Recibida desde «Reportar caso» por la ruta Seguridad a personas y bienes.", null);
        log.info("Reporte {} enviado a Seguridad a personas y bienes", reporte.getCodigo());
    }
}
