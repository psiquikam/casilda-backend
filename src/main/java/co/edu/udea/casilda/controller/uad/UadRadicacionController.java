package co.edu.udea.casilda.controller.uad;

import co.edu.udea.casilda.controller.IpCliente;
import co.edu.udea.casilda.dto.request.uad.RadicacionNdaRequest;
import co.edu.udea.casilda.dto.response.uad.UadResponses;
import co.edu.udea.casilda.service.uad.UadLimiteEnviosNda;
import co.edu.udea.casilda.service.uad.UadRadicacionService;
import co.edu.udea.casilda.service.uad.UadSinIdentidad;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Queja anónima ante la UAD (NDA). Ruta <strong>pública</strong> ({@code publico = true} en la tabla
 * {@code endpoint}). La radicación corre en una sesión anónima ({@link UadSinIdentidad}): aunque llegue un token,
 * la auditoría registra {@code ANONYMOUS} y la noticia no se asocia a nadie.
 *
 * <p>Límite de envíos por origen (T1/T2, entrega 4): 429 {@code DEMASIADOS_ENVIOS} con {@code Retry-After}. La IP
 * solo se usa en memoria como HMAC con sal efímera ({@link UadLimiteEnviosNda}); no se guarda ni se registra.</p>
 */
@RestController
@RequestMapping("/uad/noticias-anonimas")
@RequiredArgsConstructor
@Tag(name = "UAD — Radicación", description = "Queja anónima (NDA)")
public class UadRadicacionController {

    private final UadRadicacionService service;
    private final UadLimiteEnviosNda limite;

    @PostMapping
    @Operation(operationId = "radicarNoticiaAnonima", summary = "Radicar una queja anónima (201 con el consecutivo NDA)")
    public ResponseEntity<UadResponses.RadicacionNda> radicar(@Valid @RequestBody RadicacionNdaRequest cuerpo, final HttpServletRequest request) {
        // Después de @Valid: un cuerpo inválido no consume cupo.
        limite.registrar(IpCliente.de(request));
        return ResponseEntity.status(HttpStatus.CREATED).cacheControl(CacheControl.noStore()).body(UadSinIdentidad.ejecutar(() -> service.radicarNda(cuerpo)));
    }
}
