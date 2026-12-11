package co.edu.udea.casilda.controller.seguridad;

import co.edu.udea.casilda.dto.request.seguridad.AsignarResponsableSolicitudRequest;
import co.edu.udea.casilda.dto.response.seguridad.ListaSeguridadResponse;
import co.edu.udea.casilda.dto.response.seguridad.SolicitudAcompanamientoSpybResponse;
import co.edu.udea.casilda.service.seguridad.SolicitudSeguridadService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Controlador REST de la bandeja SPyB de solicitudes de acompañamiento.
 */
@RestController
@RequestMapping("/seguridad/solicitudes-acompanamiento")
@RequiredArgsConstructor
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "SPyB — Solicitudes de acompañamiento", description = "Solicitudes radicadas desde Seguridad y su asignación")
public class SolicitudSeguridadController {

    private final SolicitudSeguridadService service;

    @GetMapping
    @Operation(summary = "Listar solicitudes radicadas desde SPyB",
            description = "Analista, Central, coordinación y ADMIN ven todas, con quién las registró. "
                    + "`asignada=true|false` filtra por responsable. Solo datos mínimos. **Requiere autenticación.**")
    @ApiResponse(responseCode = "200", description = "Página de solicitudes")
    public ResponseEntity<ListaSeguridadResponse<SolicitudAcompanamientoSpybResponse>> listar(
            @RequestParam(required = false) Boolean asignada,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(service.listar(asignada, page, size));
    }

    @PatchMapping("/{id}/asignacion")
    @Operation(summary = "Asignar el responsable operativo",
            description = "Solo la Central o el analista. No cambia el reparto del Equipo de Atención. Una nueva "
                    + "asignación reemplaza la anterior y queda en el historial. **Requiere autenticación.**")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "Solicitud asignada"),
            @ApiResponse(responseCode = "400", description = "Datos inválidos"),
            @ApiResponse(responseCode = "403", description = "Rol sin permiso"),
            @ApiResponse(responseCode = "404", description = "No es una solicitud radicada desde SPyB")
    })
    public ResponseEntity<SolicitudAcompanamientoSpybResponse> asignar(
            @PathVariable Long id, @Valid @RequestBody AsignarResponsableSolicitudRequest request) {
        return ResponseEntity.ok(service.asignar(id, request));
    }
}
