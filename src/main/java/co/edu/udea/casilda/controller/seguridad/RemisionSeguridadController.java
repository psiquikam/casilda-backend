package co.edu.udea.casilda.controller.seguridad;

import co.edu.udea.casilda.dto.request.seguridad.ConsecutivoUadRequest;
import co.edu.udea.casilda.dto.request.seguridad.CrearRemisionSeguridadRequest;
import co.edu.udea.casilda.dto.request.seguridad.RadicadoUadRequest;
import co.edu.udea.casilda.dto.request.seguridad.RegistrarRequerimientoUadRequest;
import co.edu.udea.casilda.dto.response.seguridad.RemisionRecibidaResponse;
import co.edu.udea.casilda.dto.response.seguridad.RemisionSeguridadResponse;
import co.edu.udea.casilda.dto.response.seguridad.RequerimientoUadResponse;
import co.edu.udea.casilda.service.seguridad.RemisionSeguridadService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/seguridad")
@RequiredArgsConstructor
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "SPyB — Remisiones", description = "Remisiones de Seguridad y requerimientos de la UAD")
public class RemisionSeguridadController {

    private static final CacheControl SIN_CACHE = CacheControl.noStore();

    private final RemisionSeguridadService service;

    @PostMapping("/remisiones")
    @Operation(summary = "Remitir una actuación")
    public ResponseEntity<RemisionSeguridadResponse> crear(@Valid @RequestBody CrearRemisionSeguridadRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.crear(request));
    }

    @GetMapping("/remisiones")
    @Operation(summary = "Remisiones hechas por Seguridad")
    public ResponseEntity<List<RemisionSeguridadResponse>> listar() {
        return ResponseEntity.ok().cacheControl(SIN_CACHE).body(service.listar());
    }

    @GetMapping("/remisiones-recibidas")
    @Operation(summary = "Lo que Seguridad remitió a Equipo de Atención o a Línea Alma")
    public ResponseEntity<List<RemisionRecibidaResponse>> recibidas(Authentication auth) {
        return ResponseEntity.ok().cacheControl(SIN_CACHE).body(service.recibidas(auth));
    }

    @PatchMapping("/remisiones/{id}/uad-consecutivo")
    @Operation(summary = "Registrar el consecutivo de recibido de la UAD")
    public ResponseEntity<RemisionSeguridadResponse> consecutivo(@PathVariable Long id,
            @Valid @RequestBody ConsecutivoUadRequest request) {
        return ResponseEntity.ok(service.registrarConsecutivo(id, request.getConsecutivo()));
    }

    @PatchMapping("/remisiones/{id}/uad-radicado")
    @Operation(summary = "Registrar el radicado disciplinario de la UAD")
    public ResponseEntity<RemisionSeguridadResponse> radicado(@PathVariable Long id,
            @Valid @RequestBody RadicadoUadRequest request) {
        return ResponseEntity.ok(service.registrarRadicado(id, request));
    }

    @PostMapping("/remisiones/uad/requerimientos")
    @Operation(summary = "Registrar un requerimiento de la UAD")
    public ResponseEntity<RequerimientoUadResponse> requerimiento(
            @Valid @RequestBody RegistrarRequerimientoUadRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.registrarRequerimiento(request));
    }

    @GetMapping("/remisiones/uad/requerimientos")
    @Operation(summary = "Requerimientos de la UAD")
    public ResponseEntity<List<RequerimientoUadResponse>> requerimientos(
            @RequestParam(required = false) Long idRemision) {
        return ResponseEntity.ok().cacheControl(SIN_CACHE).body(service.listarRequerimientos(idRemision));
    }
}
