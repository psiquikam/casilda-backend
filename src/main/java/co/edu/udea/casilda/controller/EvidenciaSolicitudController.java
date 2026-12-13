package co.edu.udea.casilda.controller;

import co.edu.udea.casilda.service.EvidenciaSolicitudService;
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
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.nio.charset.StandardCharsets;
import java.util.List;

@RestController
@RequestMapping("/solicitudes/acompanamiento/{solicitudId}/evidencias")
@RequiredArgsConstructor
public class EvidenciaSolicitudController {
    private final EvidenciaSolicitudService service;

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<List<EvidenciaSolicitudService.Datos>> adjuntar(
            @PathVariable Long solicitudId, @RequestPart("archivos") List<MultipartFile> archivos) {
        return ResponseEntity.status(HttpStatus.CREATED).cacheControl(CacheControl.noStore())
                .body(service.adjuntar(solicitudId, archivos));
    }

    @GetMapping
    public ResponseEntity<List<EvidenciaSolicitudService.Datos>> listar(@PathVariable Long solicitudId) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(service.listar(solicitudId));
    }

    @GetMapping("/{evidenciaId}/descarga")
    public ResponseEntity<Resource> descargar(@PathVariable Long solicitudId, @PathVariable Long evidenciaId) {
        var archivo = service.descargar(solicitudId, evidenciaId);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename(archivo.nombre(), StandardCharsets.UTF_8).build().toString())
                .header("X-Content-Type-Options", "nosniff")
                .contentType(MediaType.parseMediaType(archivo.tipoContenido())).body(archivo.contenido());
    }
}
