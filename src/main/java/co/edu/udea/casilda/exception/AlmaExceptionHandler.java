package co.edu.udea.casilda.exception;

import co.edu.udea.casilda.controller.AgendaPsicologiaController;
import co.edu.udea.casilda.controller.AtencionAlmaController;
import co.edu.udea.casilda.controller.AuditoriaAlmaController;
import co.edu.udea.casilda.controller.BandejaAphController;
import co.edu.udea.casilda.controller.BandejaPsicologiaController;
import co.edu.udea.casilda.controller.CasoPsicologiaController;
import co.edu.udea.casilda.controller.ConsultaPreviaAlmaController;
import co.edu.udea.casilda.controller.ContencionPostCierreController;
import co.edu.udea.casilda.controller.DerivacionInternaAlmaController;
import co.edu.udea.casilda.controller.NotificacionesPsicologiaController;
import co.edu.udea.casilda.controller.NovedadPsicologiaController;
import co.edu.udea.casilda.controller.RecontactoPsicologiaController;
import co.edu.udea.casilda.controller.RutaExternaAlmaController;
import java.util.Map;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * Errores con la forma de Línea Alma ({codigo, mensaje, detalles}) para los controladores de /alma que no
 * declaran su propio manejador. Va antes del manejador global, que respondería 500 a un JSON ilegible.
 */
@RestControllerAdvice(assignableTypes = {
        AtencionAlmaController.class, AuditoriaAlmaController.class, BandejaAphController.class,
        BandejaPsicologiaController.class, ConsultaPreviaAlmaController.class, ContencionPostCierreController.class,
        DerivacionInternaAlmaController.class, NotificacionesPsicologiaController.class,
        NovedadPsicologiaController.class, RecontactoPsicologiaController.class, RutaExternaAlmaController.class,
        CasoPsicologiaController.class, AgendaPsicologiaController.class})
@Order(Ordered.HIGHEST_PRECEDENCE)
public class AlmaExceptionHandler {

    @ExceptionHandler(AtencionAlmaException.class)
    public ResponseEntity<Map<String, Object>> error(AtencionAlmaException ex) {
        return ResponseEntity.status(ex.getStatus()).contentType(MediaType.APPLICATION_JSON).body(Map.of(
                "codigo", ex.getCodigo(), "mensaje", ex.getMessage(), "detalles", ex.getDetalles()));
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<Map<String, Object>> jsonIlegible(HttpMessageNotReadableException ex) {
        return ResponseEntity.badRequest().body(Map.of("codigo", "VALIDACION",
                "mensaje", "Revise el formato de los datos enviados.", "detalles", Map.of()));
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<Map<String, Object>> sinPermiso(AccessDeniedException ex) {
        return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of("codigo", "SIN_PERMISO",
                "mensaje", "No tiene permiso para realizar esta acción.", "detalles", Map.of()));
    }
}
