package co.edu.udea.casilda.service;

import co.edu.udea.casilda.dto.response.MiReporteResponse;
import co.edu.udea.casilda.exception.ResourceNotFoundException;
import co.edu.udea.casilda.model.entity.EvidenciaReporte;
import co.edu.udea.casilda.model.entity.ReporteCaso;
import co.edu.udea.casilda.model.entity.RutaActivacion;
import co.edu.udea.casilda.model.enums.EstadoReporteRutaEnum;
import co.edu.udea.casilda.repository.ReporteCasoRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** HU-04: cada persona ve solo sus reportes; lo ajeno responde 404. */
class MisReportesServiceTest {

    private final ReporteCasoRepository repo = mock(ReporteCasoRepository.class);
    private final MisReportesService servicio = new MisReportesService(repo);

    @AfterEach
    void limpiar() {
        SecurityContextHolder.clearContext();
    }

    private void sesion(final String correo) {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(correo, "n/a", List.of()));
    }

    private ReporteCaso reporte(final String codigo, final String descripcion, final EstadoReporteRutaEnum estado) {
        final ReporteCaso r = new ReporteCaso();
        r.setCodigo(codigo);
        r.setFechaRegistro(Instant.parse("2026-12-14T15:00:00Z"));
        r.setDescripcionHechos(descripcion);
        r.setEstadoRuta(estado);
        final RutaActivacion ruta = new RutaActivacion();
        ruta.setNombre("Ruta Violeta");
        r.setRutaActivacion(ruta);
        return r;
    }

    @Test
    void elListadoUsaElCorreoDeLaSesionYAcortaElRelato() {
        sesion("persona@example.com");
        final String largo = "a".repeat(300);
        when(repo.findByUsuarioEmailIgnoreCase(eq("persona@example.com"), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(reporte("CAS-1", largo, EstadoReporteRutaEnum.SOLICITADA))));

        final MiReporteResponse r = servicio.listar(0, 10).getContent().get(0);

        assertEquals("CAS-1", r.getCodigo());
        assertEquals("Recibido, en revisión", r.getEstadoEtiqueta());
        assertTrue(r.getResumen().length() <= 141);
        assertTrue(r.getResumen().endsWith("…"));
        assertNull(r.getDescripcionHechos(), "el listado no lleva el relato completo");
    }

    @Test
    void elDetalleIncluyeElRelatoYLasEvidencias() {
        sesion("persona@example.com");
        final ReporteCaso r = reporte("CAS-2", "Relato completo", EstadoReporteRutaEnum.ACTIVA);
        r.setTipoLugar("externo");
        r.setLugarDetalleExterno("Parque del barrio");
        final EvidenciaReporte e = new EvidenciaReporte();
        e.setNombreOriginal("foto.png");
        e.setTamanoBytes(2048L);
        r.getEvidencias().add(e);
        when(repo.findByCodigoAndUsuarioEmailIgnoreCase("CAS-2", "persona@example.com")).thenReturn(Optional.of(r));

        final MiReporteResponse d = servicio.obtener("CAS-2");

        assertEquals("Relato completo", d.getDescripcionHechos());
        assertEquals("Parque del barrio", d.getLugar());
        assertEquals("Ruta activada", d.getEstadoEtiqueta());
        assertEquals(1, d.getCantidadEvidencias());
        assertEquals("foto.png", d.getEvidencias().get(0).getNombre());
    }

    @Test
    void unReporteAjenoOInexistenteRespondeLoMismo() {
        sesion("persona@example.com");
        when(repo.findByCodigoAndUsuarioEmailIgnoreCase(any(), any())).thenReturn(Optional.empty());
        assertThrows(ResourceNotFoundException.class, () -> servicio.obtener("CAS-AJENO"));
    }

    @Test
    void sinSesionNoSeVeNada() {
        assertThrows(ResourceNotFoundException.class, () -> servicio.listar(0, 10));
    }

    @Test
    void elTamanoDePaginaTieneTope() {
        sesion("persona@example.com");
        when(repo.findByUsuarioEmailIgnoreCase(any(), any(Pageable.class))).thenAnswer(inv -> {
            final Pageable p = inv.getArgument(1);
            assertEquals(MisReportesService.TAMANO_MAXIMO, p.getPageSize());
            return new PageImpl<ReporteCaso>(List.of());
        });
        servicio.listar(-3, 5000);
    }
}
