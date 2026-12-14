package co.edu.udea.casilda.controller;

import co.edu.udea.casilda.dto.response.IntentoContactoPsicologiaResponse;
import co.edu.udea.casilda.dto.response.PrimerContactoPsicologiaResponse;
import co.edu.udea.casilda.exception.AtencionAlmaException;
import co.edu.udea.casilda.service.NovedadPsicologiaService;
import co.edu.udea.casilda.service.PrimerContactoPsicologiaService;
import com.fasterxml.jackson.databind.JsonNode;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/** Consulta y gestión del detalle de novedades derivadas a Psicología. */
@RestController
@RequestMapping("/alma/psicologia/novedades")
@RequiredArgsConstructor
@Tag(name = "Novedades Psicología")
@SecurityRequirement(name = "bearerAuth")
public class NovedadPsicologiaController {
    private final NovedadPsicologiaService service;
    private final PrimerContactoPsicologiaService primerContacto;

    @GetMapping("/{idAtencion}")
    @Operation(summary = "Consultar el detalle de una novedad de Psicología")
    public ResponseEntity<JsonNode> obtener(@PathVariable String idAtencion, Authentication auth) {
        return ResponseEntity.ok(service.obtener(idAtencion, auth));
    }

    @PatchMapping("/{idAtencion}/persona")
    @Operation(summary = "Actualizar datos de contacto y caracterización de la persona")
    public ResponseEntity<JsonNode> actualizarPersona(@PathVariable String idAtencion,
                                                       @RequestBody JsonNode request,
                                                       Authentication auth) {
        return ResponseEntity.ok(service.actualizarPersona(idAtencion, request, auth));
    }

    @GetMapping("/{idAtencion}/intentos")
    @Operation(summary = "Consultar intentos de contacto de una novedad")
    public ResponseEntity<List<IntentoContactoPsicologiaResponse>> listarIntentos(
            @PathVariable String idAtencion, Authentication auth) {
        return ResponseEntity.ok(service.listarIntentos(idAtencion, auth));
    }

    @PostMapping("/{idAtencion}/intentos")
    @Operation(summary = "Registrar un intento de contacto")
    public ResponseEntity<JsonNode> registrarIntento(@PathVariable String idAtencion,
                                                     @RequestBody JsonNode request,
                                                     Authentication auth) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.registrarIntento(idAtencion, request, auth));
    }

    @PostMapping("/{idAtencion}/primer-contacto")
    @Operation(summary = "Registrar el primer contacto y crear o vincular un caso")
    public ResponseEntity<PrimerContactoPsicologiaResponse> registrarPrimerContacto(
            @PathVariable String idAtencion, @RequestBody JsonNode request, Authentication auth) {
        return ResponseEntity.status(HttpStatus.CREATED).body(primerContacto.registrar(idAtencion, request, auth));
    }

    @PostMapping("/{idAtencion}/iniciar-atencion")
    @Operation(summary = "Iniciar la atención después de un contacto efectivo")
    public ResponseEntity<JsonNode> iniciarAtencion(@PathVariable String idAtencion,
                                                    @RequestBody JsonNode request, Authentication auth) {
        return ResponseEntity.ok(service.iniciarAtencion(idAtencion, request, auth));
    }

    @PostMapping("/{idAtencion}/reserva-caso")
    @Operation(summary = "Reservar el número del caso antes del primer contacto")
    public ResponseEntity<Map<String, String>> reservarCaso(@PathVariable String idAtencion, Authentication auth) {
        var reserva = service.reservarCaso(idAtencion, auth);
        return ResponseEntity.status(reserva.creada() ? HttpStatus.CREATED : HttpStatus.OK)
                .body(Map.of("numeroCaso", reserva.numeroCaso()));
    }

    @ExceptionHandler(AtencionAlmaException.class)
    public ResponseEntity<Map<String, Object>> error(AtencionAlmaException ex) {
        return ResponseEntity.status(ex.getStatus()).body(Map.of(
                "codigo", ex.getCodigo(), "mensaje", ex.getMessage(), "detalles", ex.getDetalles()));
    }
}
