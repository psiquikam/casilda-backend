package co.edu.udea.casilda.controller.seguridad;

import co.edu.udea.casilda.dto.request.seguridad.CrearRegistroSeguridadRequest;
import co.edu.udea.casilda.dto.response.seguridad.EvidenciaSeguridadResponse;
import co.edu.udea.casilda.dto.response.seguridad.ListaSeguridadResponse;
import co.edu.udea.casilda.dto.response.seguridad.RegistroSeguridadCreadoResponse;
import co.edu.udea.casilda.dto.response.seguridad.RegistroSeguridadResponse;
import co.edu.udea.casilda.service.seguridad.RegistroSeguridadService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * Controlador REST de las actuaciones de Seguridad a Personas y Bienes (SPyB).
 */
@RestController
@RequestMapping("/seguridad/registros")
@RequiredArgsConstructor
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "SPyB — Registros", description = "Recepción y consulta de actuaciones de seguridad")
public class RegistroSeguridadController {

    private static final CacheControl SIN_CACHE = CacheControl.noStore();

    private final RegistroSeguridadService service;

    @PostMapping
    @Operation(summary = "Registrar una actuación de seguridad",
            description = "Asigna el consecutivo SPB-AAAA-NNNNN y la fecha de registro. Quien registra se toma de "
                    + "la sesión. Roles: SPB_CENTRAL, SPB_ANALISTA, SPB_COORDINACION, ADMIN. **Requiere autenticación.**")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "201", description = "Registro creado"),
            @ApiResponse(responseCode = "400", description = "Datos inválidos (validationErrors por campo)"),
            @ApiResponse(responseCode = "403", description = "Rol sin permiso")
    })
    public ResponseEntity<RegistroSeguridadCreadoResponse> crear(@Valid @RequestBody CrearRegistroSeguridadRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.crear(request));
    }

    @GetMapping
    @Operation(summary = "Listar actuaciones",
            description = "Pestañas: TODOS (por defecto), NUEVOS, REVISION, PENDIENTE_VINCULACION, CERRADOS. "
                    + "`propios=true` devuelve solo lo registrado por el usuario en sesión; la Central siempre ve "
                    + "solo lo suyo. **Requiere autenticación.**")
    @ApiResponse(responseCode = "200", description = "Página de actuaciones")
    public ResponseEntity<ListaSeguridadResponse<RegistroSeguridadResponse>> listar(
            @RequestParam(required = false) String pestana,
            @RequestParam(defaultValue = "false") boolean propios,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok().cacheControl(SIN_CACHE).body(service.listar(pestana, propios, page, size));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Ficha de una actuación", description = "**Requiere autenticación.**")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "Actuación encontrada"),
            @ApiResponse(responseCode = "404", description = "No existe o no es visible para el usuario")
    })
    public ResponseEntity<RegistroSeguridadResponse> obtener(@PathVariable Long id) {
        return ResponseEntity.ok().cacheControl(SIN_CACHE).body(service.obtener(id));
    }

    @PostMapping(path = "/{id}/evidencias", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Adjuntar archivos a una actuación",
            description = "Parte repetida `archivos`. Máximo 5 por registro, con los límites de tamaño de ReporteEvidenciaStorageService (25 MB cada uno); "
                    + "PDF, JPG, PNG, MP4, MOV o 3GP. Solo quien hizo el registro, mientras esté NUEVO o en "
                    + "SUBSANACION_REQUERIDA. **Requiere autenticación.**")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "201", description = "Archivos adjuntos"),
            @ApiResponse(responseCode = "400", description = "Archivo, cantidad o estado inválido"),
            @ApiResponse(responseCode = "403", description = "No es quien hizo el registro")
    })
    public ResponseEntity<List<EvidenciaSeguridadResponse>> adjuntar(
            @PathVariable Long id,
            @Parameter(description = "Archivos a adjuntar") @RequestPart(value = "archivos", required = false)
            List<MultipartFile> archivos) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.adjuntar(id, archivos));
    }

    @GetMapping("/{id}/evidencias/{idEvidencia}")
    @Operation(summary = "Descargar un archivo de la actuación",
            description = "Queda registrado en el historial. **Requiere autenticación.**")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "Archivo"),
            @ApiResponse(responseCode = "404", description = "No existe o no es visible")
    })
    public ResponseEntity<Resource> descargar(@PathVariable Long id, @PathVariable Long idEvidencia) {
        final RegistroSeguridadService.Descarga d = service.descargar(id, idEvidencia);
        return ResponseEntity.ok()
                .cacheControl(SIN_CACHE)
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename(d.nombre(), StandardCharsets.UTF_8).build().toString())
                .header("X-Content-Type-Options", "nosniff")
                .contentType(MediaType.parseMediaType(d.tipo()))
                .body(d.recurso());
    }
}
