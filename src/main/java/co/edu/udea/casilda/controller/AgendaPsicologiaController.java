package co.edu.udea.casilda.controller;

import co.edu.udea.casilda.service.AgendaPsicologiaService;
import com.fasterxml.jackson.databind.JsonNode;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Agenda de controles de Psicología. Los errores los arma AlmaExceptionHandler. */
@RestController
@RequestMapping("/alma/psicologia/agenda")
@RequiredArgsConstructor
@Tag(name = "Agenda Psicología")
@SecurityRequirement(name = "bearerAuth")
public class AgendaPsicologiaController {
    private final AgendaPsicologiaService service;

    @GetMapping
    @Operation(summary = "Consultar los controles programados en un rango de días")
    public ResponseEntity<List<JsonNode>> listar(@RequestParam(required = false) String desde,
            @RequestParam(required = false) String hasta, @RequestParam(required = false) String alcance,
            Authentication auth) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(service.listar(desde, hasta, alcance, auth));
    }
}
