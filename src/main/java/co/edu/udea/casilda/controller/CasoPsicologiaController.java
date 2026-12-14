package co.edu.udea.casilda.controller;

import co.edu.udea.casilda.service.CasoPsicologiaService;
import co.edu.udea.casilda.service.ExpedientePdfPsicologiaService;
import com.fasterxml.jackson.databind.JsonNode;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Expediente, seguimientos, cierre y PDF de los casos de Psicología. Los errores los arma AlmaExceptionHandler. */
@RestController
@RequestMapping("/alma/casos")
@RequiredArgsConstructor
@Tag(name = "Casos Psicología")
@SecurityRequirement(name = "bearerAuth")
public class CasoPsicologiaController {
    private final CasoPsicologiaService service;
    private final ExpedientePdfPsicologiaService pdf;

    @GetMapping("/{numeroCaso}")
    @Operation(summary = "Consultar el expediente de un caso de Psicología")
    public ResponseEntity<JsonNode> obtener(@PathVariable String numeroCaso, Authentication auth) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(service.obtener(numeroCaso, auth));
    }

    @PostMapping("/{numeroCaso}/seguimientos")
    @Operation(summary = "Registrar un seguimiento del caso")
    public ResponseEntity<JsonNode> registrarSeguimiento(@PathVariable String numeroCaso,
            @RequestBody JsonNode request, Authentication auth) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.registrarSeguimiento(numeroCaso, request, auth));
    }

    @PostMapping("/{numeroCaso}/control/tomar")
    @Operation(summary = "Tomar el control programado de un caso")
    public ResponseEntity<JsonNode> tomarControl(@PathVariable String numeroCaso, @RequestBody JsonNode request,
            Authentication auth) {
        return ResponseEntity.ok(service.tomarControl(numeroCaso, request, auth));
    }

    @PostMapping("/{numeroCaso}/cierre")
    @Operation(summary = "Cerrar el caso con un motivo del catálogo")
    public ResponseEntity<JsonNode> cerrar(@PathVariable String numeroCaso, @RequestBody JsonNode request,
            Authentication auth) {
        return ResponseEntity.ok(service.cerrar(numeroCaso, request, auth));
    }

    @GetMapping("/{numeroCaso}/pdf")
    @Operation(summary = "Descargar el expediente de un caso cerrado en PDF")
    public ResponseEntity<byte[]> descargarPdf(@PathVariable String numeroCaso, Authentication auth) {
        byte[] contenido = pdf.generar(numeroCaso, auth);
        HttpHeaders cabeceras = new HttpHeaders();
        cabeceras.setContentType(MediaType.APPLICATION_PDF);
        cabeceras.setContentDisposition(ContentDisposition.attachment().filename(numeroCaso + ".pdf").build());
        cabeceras.setCacheControl(CacheControl.noStore());
        return ResponseEntity.ok().headers(cabeceras).body(contenido);
    }
}
