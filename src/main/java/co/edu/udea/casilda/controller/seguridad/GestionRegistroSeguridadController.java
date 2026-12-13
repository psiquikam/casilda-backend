package co.edu.udea.casilda.controller.seguridad;

import co.edu.udea.casilda.dto.request.seguridad.CrearCasoRegistroRequest;
import co.edu.udea.casilda.dto.request.seguridad.MotivoRequest;
import co.edu.udea.casilda.dto.request.seguridad.ObservacionRequest;
import co.edu.udea.casilda.dto.request.seguridad.VincularCasoRequest;
import co.edu.udea.casilda.dto.response.seguridad.ConteosBandejaResponse;
import co.edu.udea.casilda.dto.response.seguridad.ListaSeguridadResponse;
import co.edu.udea.casilda.dto.response.seguridad.RegistroSeguridadResponse;
import co.edu.udea.casilda.dto.response.seguridad.SugerenciaCasoResponse;
import co.edu.udea.casilda.service.seguridad.GestionRegistroSeguridadService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Controlador REST de la gestión del analista de riesgos sobre los registros de seguridad.
 */
@RestController
@RequestMapping("/seguridad")
@RequiredArgsConstructor
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "SPyB — Gestión del analista", description = "Bandeja, observaciones, vinculación y decisiones sobre registros")
public class GestionRegistroSeguridadController {

    private static final CacheControl SIN_CACHE = CacheControl.noStore();

    private final GestionRegistroSeguridadService service;

    @GetMapping("/analista/conteos")
    @Operation(summary = "Contadores de las pestañas de la bandeja",
            description = "Analista, coordinación y ADMIN. Acompañamientos, cámaras, remisiones y UAD quedan en 0 "
                    + "hasta que existan esos módulos. **Requiere autenticación.**")
    @ApiResponse(responseCode = "200", description = "Contadores")
    public ResponseEntity<ConteosBandejaResponse> conteos() {
        return ResponseEntity.ok().cacheControl(SIN_CACHE).body(service.conteos());
    }

    @GetMapping("/analista/bandeja")
    @Operation(summary = "Bandeja del analista",
            description = "Pestañas: NUEVOS (por defecto), REVISION (incluye subsanación), PENDIENTE_VINCULACION, "
                    + "CERRADOS y TODOS. **Requiere autenticación.**")
    @ApiResponse(responseCode = "200", description = "Página de registros")
    public ResponseEntity<ListaSeguridadResponse<RegistroSeguridadResponse>> bandeja(
            @RequestParam(required = false) String pestana,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok().cacheControl(SIN_CACHE).body(service.bandeja(pestana, page, size));
    }

    @GetMapping("/casos/sugerencias-vinculacion")
    @Operation(summary = "Casos con la misma identificación",
            description = "Sugerencias para la vinculación manual: nunca vincula por sí sola. La consulta queda en "
                    + "el historial. **Requiere autenticación.**")
    @ApiResponse(responseCode = "200", description = "Casos encontrados (puede ser vacío)")
    public ResponseEntity<List<SugerenciaCasoResponse>> sugerencias(@RequestParam String numeroDocumento) {
        return ResponseEntity.ok().cacheControl(SIN_CACHE).body(service.sugerencias(numeroDocumento));
    }

    @PostMapping("/registros/{id}/observaciones")
    @Operation(summary = "Agregar una observación",
            description = "Acumulativas: nunca sobrescriben. El origen (ANALISTA o CENTRAL) sale de la sesión. "
                    + "**Requiere autenticación.**")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "201", description = "Ficha actualizada"),
            @ApiResponse(responseCode = "404", description = "No existe o no es visible")
    })
    public ResponseEntity<RegistroSeguridadResponse> observar(@PathVariable Long id, @Valid @RequestBody ObservacionRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.observar(id, request));
    }

    @PostMapping("/registros/{id}/vincular-caso")
    @Operation(summary = "Vincular a un caso existente", description = "Solo el analista, con justificación. **Requiere autenticación.**")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "Registro vinculado"),
            @ApiResponse(responseCode = "404", description = "Registro o caso no encontrado"),
            @ApiResponse(responseCode = "409", description = "El registro ya está cerrado")
    })
    public ResponseEntity<RegistroSeguridadResponse> vincular(@PathVariable Long id, @Valid @RequestBody VincularCasoRequest request) {
        return ResponseEntity.ok(service.vincular(id, request));
    }

    @PostMapping("/registros/{id}/declarar-independiente")
    @Operation(summary = "Cerrar como actuación independiente", description = "Solo el analista. Cuerpo: `{ motivo }`. **Requiere autenticación.**")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "Registro cerrado"),
            @ApiResponse(responseCode = "409", description = "El registro ya está cerrado")
    })
    public ResponseEntity<RegistroSeguridadResponse> declararIndependiente(@PathVariable Long id, @Valid @RequestBody MotivoRequest request) {
        return ResponseEntity.ok(service.declararIndependiente(id, request.getMotivo()));
    }

    @PostMapping("/registros/{id}/solicitar-subsanacion")
    @Operation(summary = "Devolver a quien registró para subsanar",
            description = "Solo el analista. Cuerpo: `{ motivoSubsanacion }`. **Requiere autenticación.**")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "Subsanación solicitada"),
            @ApiResponse(responseCode = "409", description = "El registro ya está cerrado o en subsanación")
    })
    public ResponseEntity<RegistroSeguridadResponse> solicitarSubsanacion(@PathVariable Long id, @Valid @RequestBody MotivoRequest request) {
        return ResponseEntity.ok(service.solicitarSubsanacion(id, request.getMotivo()));
    }

    @PostMapping("/registros/{id}/crear-caso")
    @Operation(summary = "Clasificar y pedir el caso al Equipo de Atención",
            description = "Solo el analista. Guarda la clasificación y radica una solicitud en la bandeja de reparto "
                    + "del Equipo de Atención, que abre el caso por su flujo normal. El registro queda en "
                    + "CASO_SOLICITADO con `idSolicitud`; `idCaso` aparece cuando ese equipo abre el caso. "
                    + "**Requiere autenticación.**")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "201", description = "Solicitud radicada"),
            @ApiResponse(responseCode = "400", description = "Falta clasificación o identificación de la víctima"),
            @ApiResponse(responseCode = "409", description = "El registro ya está cerrado o ya tiene solicitud")
    })
    public ResponseEntity<RegistroSeguridadResponse> crearCaso(@PathVariable Long id, @Valid @RequestBody CrearCasoRegistroRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.crearCaso(id, request));
    }
}
