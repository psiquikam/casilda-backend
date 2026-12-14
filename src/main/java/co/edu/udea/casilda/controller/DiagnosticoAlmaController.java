package co.edu.udea.casilda.controller;

import co.edu.udea.casilda.service.DiagnosticoAlmaService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Búsqueda de diagnósticos CIE-10 para la evaluación de Psicología. Los errores los arma AlmaExceptionHandler. */
@RestController
@RequestMapping("/alma/diagnosticos")
@RequiredArgsConstructor
@Tag(name = "Diagnósticos ALMA")
@SecurityRequirement(name = "bearerAuth")
public class DiagnosticoAlmaController {
    private final DiagnosticoAlmaService service;

    public record Diagnostico(String codigo, String nombre) {}

    @GetMapping
    @Operation(summary = "Buscar diagnósticos vigentes por código o nombre")
    public ResponseEntity<List<Diagnostico>> buscar(@RequestParam(required = false) String q,
                                                    @RequestParam(required = false) Integer limite,
                                                    Authentication auth) {
        return ResponseEntity.ok(service.buscar(q, limite, auth).stream()
                .map(d -> new Diagnostico(d.getCodigo(), d.getNombre())).toList());
    }
}
