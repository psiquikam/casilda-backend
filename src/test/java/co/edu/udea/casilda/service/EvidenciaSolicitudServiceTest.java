package co.edu.udea.casilda.service;

import co.edu.udea.casilda.model.entity.EvidenciaSolicitud;
import co.edu.udea.casilda.model.entity.SolicitudAtencion;
import co.edu.udea.casilda.repository.EvidenciaSolicitudRepository;
import co.edu.udea.casilda.repository.SolicitudAtencionRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class EvidenciaSolicitudServiceTest {
    @TempDir Path directorio;
    @Mock SolicitudAtencionRepository solicitudes;
    @Mock EvidenciaSolicitudRepository evidencias;
    @Mock SolicitudAcompanamientoService acceso;

    ReporteEvidenciaStorageService almacenamiento;
    EvidenciaSolicitudService service;

    @BeforeEach
    void preparar() {
        almacenamiento = new ReporteEvidenciaStorageService();
        ReflectionTestUtils.setField(almacenamiento, "directorio", directorio.toString());
        service = new EvidenciaSolicitudService(solicitudes, evidencias, acceso, almacenamiento);
        TransactionSynchronizationManager.initSynchronization();
    }

    @AfterEach
    void limpiar() {
        TransactionSynchronizationManager.clearSynchronization();
    }

    @Test
    void guardaYRecuperaElMismoArchivo() throws Exception {
        SolicitudAtencion solicitud = new SolicitudAtencion();
        solicitud.setId(7L);
        when(solicitudes.findByIdForUpdate(7L)).thenReturn(Optional.of(solicitud));
        when(solicitudes.findById(7L)).thenReturn(Optional.of(solicitud));
        when(evidencias.findBySolicitudIdOrderByIdAsc(7L)).thenReturn(List.of());
        when(evidencias.saveAllAndFlush(any())).thenAnswer(invocacion -> {
            List<EvidenciaSolicitud> guardadas = invocacion.getArgument(0);
            guardadas.getFirst().setId(3L);
            return guardadas;
        });
        byte[] pdf = "%PDF-1.4 prueba sintetica".getBytes();
        var resultado = service.adjuntar(7L, List.of(new MockMultipartFile("archivos", "prueba.pdf", "application/pdf", pdf)));
        assertEquals("prueba.pdf", resultado.getFirst().nombre());
        verify(acceso).exigirAccesoAdjuntar(solicitud);

        verify(evidencias).saveAllAndFlush(any());
        String nombre;
        try (var archivos = Files.list(directorio)) {
            nombre = archivos.findFirst().orElseThrow().getFileName().toString();
        }
        EvidenciaSolicitud guardada = new EvidenciaSolicitud();
        guardada.setNombreAlmacenado(nombre);
        guardada.setNombreOriginal("prueba.pdf");
        guardada.setTipoContenido("application/pdf");
        when(evidencias.findByIdAndSolicitudId(3L, 7L)).thenReturn(Optional.of(guardada));
        assertArrayEquals(pdf, service.descargar(7L, 3L).contenido().getContentAsByteArray());
        verify(acceso).exigirAccesoLectura(solicitud);
    }

    @Test
    void guardaYRecuperaUnaImagenPng() throws Exception {
        byte[] imagen = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 1, 2, 3};
        var guardada = almacenamiento.guardar(new MockMultipartFile("archivos", "imagen.png", "image/png", imagen));
        assertArrayEquals(imagen, almacenamiento.cargar(guardada.nombreAlmacenado()).getContentAsByteArray());
    }

    @Test
    void limpiaArchivosSiFallaLaTransaccion() throws Exception {
        SolicitudAtencion solicitud = new SolicitudAtencion();
        when(solicitudes.findByIdForUpdate(7L)).thenReturn(Optional.of(solicitud));
        when(evidencias.findBySolicitudIdOrderByIdAsc(7L)).thenReturn(List.of());
        var pdf = new MockMultipartFile("archivos", "prueba.pdf", "application/pdf", "%PDF-1.4".getBytes());
        var invalido = new MockMultipartFile("archivos", "falso.png", "image/png", "no es png".getBytes());
        assertThrows(IllegalArgumentException.class, () -> service.adjuntar(7L, List.of(pdf, invalido)));
        for (TransactionSynchronization sincronizacion : TransactionSynchronizationManager.getSynchronizations()) {
            sincronizacion.afterCompletion(TransactionSynchronization.STATUS_ROLLED_BACK);
        }
        try (var archivos = Files.list(directorio)) {
            assertEquals(0, archivos.count());
        }
    }

    @Test
    void rechazaArchivoMayorDeVeinticincoMebibytes() {
        SolicitudAtencion solicitud = new SolicitudAtencion();
        when(solicitudes.findByIdForUpdate(7L)).thenReturn(Optional.of(solicitud));
        when(evidencias.findBySolicitudIdOrderByIdAsc(7L)).thenReturn(List.of());
        MultipartFile grande = mock(MultipartFile.class);
        when(grande.getSize()).thenReturn(25L * 1024 * 1024 + 1);
        assertTrue(assertThrows(IllegalArgumentException.class, () -> service.adjuntar(7L, List.of(grande)))
                .getMessage().contains("25 MB"));
    }

    @Test
    void rechazaExcederElLimiteAcumuladoDeLaSolicitud() {
        when(solicitudes.findByIdForUpdate(7L)).thenReturn(Optional.of(new SolicitudAtencion()));
        List<EvidenciaSolicitud> existentes = java.util.stream.IntStream.range(0, 4).mapToObj(i -> {
            EvidenciaSolicitud evidencia = new EvidenciaSolicitud();
            evidencia.setTamanoBytes(25L * 1024 * 1024);
            return evidencia;
        }).toList();
        when(evidencias.findBySolicitudIdOrderByIdAsc(7L)).thenReturn(existentes);
        MultipartFile adicional = mock(MultipartFile.class);
        when(adicional.getSize()).thenReturn(1L);
        assertTrue(assertThrows(IllegalArgumentException.class, () -> service.adjuntar(7L, List.of(adicional)))
                .getMessage().contains("100 MB"));
    }
}
