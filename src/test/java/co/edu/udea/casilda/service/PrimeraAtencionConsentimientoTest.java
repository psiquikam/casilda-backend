package co.edu.udea.casilda.service;

import co.edu.udea.casilda.dto.request.PestanaDatosComplementariosRequest;
import co.edu.udea.casilda.dto.request.PestanaDatosPersonaRequest;
import co.edu.udea.casilda.dto.request.PestanaDocumentacionRequest;
import co.edu.udea.casilda.dto.request.PestanaRegistroAtencionRequest;
import co.edu.udea.casilda.dto.request.PestanaAcuerdosRequest;
import co.edu.udea.casilda.dto.request.PestanaApreciacionesRequest;
import co.edu.udea.casilda.dto.response.AtencionResponse;
import co.edu.udea.casilda.dto.response.CasoResponse;
import co.edu.udea.casilda.model.entity.Atencion;
import co.edu.udea.casilda.model.entity.ArchivoConsentimiento;
import co.edu.udea.casilda.model.entity.Caso;
import co.edu.udea.casilda.model.entity.Cita;
import co.edu.udea.casilda.model.entity.EstadoCita;
import co.edu.udea.casilda.model.entity.SolicitudAtencion;
import co.edu.udea.casilda.model.entity.TipoServicio;
import co.edu.udea.casilda.model.entity.Usuario;
import co.edu.udea.casilda.model.entity.ApreciacionAtencion;
import co.edu.udea.casilda.model.entity.ApreciacionAtencionId;
import co.edu.udea.casilda.model.entity.ApreciacionAdicionalAtencion;
import co.edu.udea.casilda.model.entity.TipoApreciacion;
import co.edu.udea.casilda.model.entity.RutaAtencion;
import co.edu.udea.casilda.model.entity.RemisionAtencion;
import co.edu.udea.casilda.model.entity.TipoRemision;
import co.edu.udea.casilda.model.enums.EstadoCitaEnum;
import co.edu.udea.casilda.repository.ArchivoConsentimientoRepository;
import co.edu.udea.casilda.repository.AtencionRepository;
import co.edu.udea.casilda.repository.CasoRepository;
import co.edu.udea.casilda.repository.CitaRepository;
import co.edu.udea.casilda.repository.TipoServicioRepository;
import co.edu.udea.casilda.repository.UsuarioRepository;
import co.edu.udea.casilda.repository.RutaAtencionRepository;
import co.edu.udea.casilda.repository.RemisionAtencionRepository;
import co.edu.udea.casilda.repository.ApreciacionAtencionRepository;
import co.edu.udea.casilda.repository.TipoRemisionRepository;
import co.edu.udea.casilda.repository.ApreciacionAdicionalAtencionRepository;
import co.edu.udea.casilda.repository.TipoApreciacionRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.ArgumentCaptor;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;
import java.util.Optional;
import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PrimeraAtencionConsentimientoTest {
    @Mock private CasoService casoService;
    @Mock private CitaService citaService;
    @Mock private CitaRepository citaRepository;
    @Mock private CasoRepository casoRepository;
    @Mock private AtencionRepository atencionRepository;
    @Mock private ArchivoConsentimientoRepository archivoConsentimientoRepository;
    @Mock private UsuarioRepository usuarioRepository;
    @Mock private TipoServicioRepository tipoServicioRepository;
    @Mock private RutaAtencionRepository rutaAtencionRepository;
    @Mock private RemisionAtencionRepository remisionAtencionRepository;
    @Mock private ApreciacionAtencionRepository apreciacionAtencionRepository;
    @Mock private TipoRemisionRepository tipoRemisionRepository;
    @Mock private ApreciacionAdicionalAtencionRepository apreciacionAdicionalAtencionRepository;
    @Mock private TipoApreciacionRepository tipoApreciacionRepository;
    @org.mockito.Spy
    private GrupoAtencionService grupoAtencionService;

    @InjectMocks private AtencionService atencionService;

    @AfterEach
    void limpiarSeguridad() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void recuperaPestanasGuardadasSinEliminarSuContenido() {
        Atencion atencion = new Atencion();
        atencion.setLogroAcuerdo(true);
        when(atencionRepository.findById(20L)).thenReturn(Optional.of(atencion));
        when(apreciacionAtencionRepository.findByIdIdAtencion(20L)).thenReturn(List.of(
                ApreciacionAtencion.builder().id(new ApreciacionAtencionId(20L, 1)).descripcion("Concepto").build()));
        ApreciacionAdicionalAtencion adicional = new ApreciacionAdicionalAtencion();
        adicional.setIdTipoApreciacion(1);
        adicional.setDescripcion("Otro concepto");
        when(apreciacionAdicionalAtencionRepository.findByIdAtencionOrderByIdAsc(20L))
                .thenReturn(List.of(adicional));
        when(rutaAtencionRepository.findByIdAtencion(20L))
                .thenReturn(List.of(new RutaAtencion(20L, 1, 3, "Otra ruta")));
        LocalDateTime fecha = LocalDateTime.of(2026, 12, 2, 10, 30);
        when(remisionAtencionRepository.findByIdAtencion(20L))
                .thenReturn(List.of(new RemisionAtencion(20L, 4, "Destino", fecha)));
        TipoRemision tipo = new TipoRemision();
        tipo.setNombre("Institución");
        when(tipoRemisionRepository.findById(4)).thenReturn(Optional.of(tipo));

        var detalle = atencionService.obtenerDetallePestanas(20L);
        assertEquals(true, detalle.logroAcuerdo());
        assertEquals("Concepto", detalle.apreciaciones().get(0).descripcion());
        assertEquals("Otro concepto", detalle.apreciaciones().get(1).descripcion());
        assertEquals("Otra ruta", detalle.rutas().get(0).cual());
        assertEquals("Institución", detalle.remisiones().get(0).tipo());
        assertEquals(fecha, detalle.remisiones().get(0).fecha());
        verify(apreciacionAtencionRepository, never()).deleteAll(any());
    }

    @Test
    void guardaVariasApreciacionesDelMismoTipo() {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("profesional", "test", List.of()));
        when(usuarioRepository.findByEmail("profesional")).thenReturn(Optional.of(new Usuario()));
        Atencion atencion = new Atencion();
        atencion.setId(20L);
        when(atencionRepository.findById(20L)).thenReturn(Optional.of(atencion));
        TipoApreciacion tipo = new TipoApreciacion();
        tipo.setId(1);
        when(tipoApreciacionRepository.findById(1)).thenReturn(Optional.of(tipo));
        var primera = new PestanaApreciacionesRequest.ApreciacionRequest();
        primera.setIdTipoApreciacion(1);
        primera.setDescripcion("Primera");
        var segunda = new PestanaApreciacionesRequest.ApreciacionRequest();
        segunda.setIdTipoApreciacion(1);
        segunda.setDescripcion("Segunda");
        var request = new PestanaApreciacionesRequest();
        request.setIdAtencion(20L);
        request.setApreciaciones(List.of(primera, segunda));
        atencionService.registrarPestanaApreciaciones(request);
        ArgumentCaptor<ApreciacionAtencion> principal = ArgumentCaptor.forClass(ApreciacionAtencion.class);
        ArgumentCaptor<ApreciacionAdicionalAtencion> adicional = ArgumentCaptor.forClass(ApreciacionAdicionalAtencion.class);
        verify(apreciacionAtencionRepository).save(principal.capture());
        verify(apreciacionAdicionalAtencionRepository).save(adicional.capture());
        assertEquals("Primera", principal.getValue().getDescripcion());
        assertEquals("Segunda", adicional.getValue().getDescripcion());
    }

    @Test
    void rechazaConsentimientoAusenteOVacioSinCrearCaso() {
        PestanaRegistroAtencionRequest request = nuevaPrimeraAtencion();
        assertThrows(IllegalArgumentException.class, () -> atencionService.registrarPestanaAtencion(request));
        request.setArchivoConsentimientoContenido("%%%");
        assertThrows(IllegalArgumentException.class, () -> atencionService.registrarPestanaAtencion(request));
        verify(casoService, never()).registrarPestanaDatosPersona(any());
    }

    @Test
    void rechazaDocumentacionAusenteOIncompletaSinCrearCaso() {
        PestanaRegistroAtencionRequest request = nuevaPrimeraAtencion();
        request.setArchivoConsentimientoContenido("cGRm");
        request.setDocumentacionCaso(null);
        assertThrows(IllegalArgumentException.class, () -> atencionService.registrarPestanaAtencion(request));
        request.setDocumentacionCaso(new PestanaDocumentacionRequest());
        assertThrows(IllegalArgumentException.class, () -> atencionService.registrarPestanaAtencion(request));
        request.getDocumentacionCaso().setViolenciabasadagenero(true);
        assertThrows(IllegalArgumentException.class, () -> atencionService.registrarPestanaAtencion(request));
        verify(casoService, never()).registrarPestanaDatosPersona(any());
    }

    @Test
    void creaCasoYGuardaConsentimientoEnLaPrimeraAtencion() {
        PestanaRegistroAtencionRequest request = nuevaPrimeraAtencion();
        request.setArchivoConsentimientoContenido("cGRm");
        Cita cita = citaAtendida();
        Caso caso = new Caso();
        caso.setId(10L);
        caso.setCita(cita);
        Atencion atencion = new Atencion();
        atencion.setId(20L);
        atencion.setCaso(caso);
        atencion.setCita(cita);

        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("profesional", "test", List.of()));
        when(usuarioRepository.findByEmail("profesional")).thenReturn(Optional.of(new Usuario()));
        when(citaRepository.findById(1L)).thenReturn(Optional.of(cita));
        when(casoService.registrarPestanaDatosPersona(any())).thenReturn(
                CasoResponse.builder().id(10L).codigo("CAS-10").build());
        when(casoRepository.findById(10L)).thenReturn(Optional.of(caso));
        when(atencionRepository.findByCasoIdAndCitaId(10L, 1L)).thenReturn(Optional.of(atencion));

        AtencionResponse response = atencionService.registrarPestanaAtencion(request);
        assertEquals(10L, response.getCasoId());
        assertEquals("CAS-10", response.getCodigoCaso());
        assertEquals(20L, response.getId());
        verify(casoService).registrarPestanaDatosComplementarios(request.getDatosComplementarios());
        verify(casoService).registrarPestanaDocumentacion(request.getDocumentacionCaso());
        assertEquals(10L, request.getDocumentacionCaso().getIdCaso());
        verify(archivoConsentimientoRepository).save(any());
        verify(citaService, never()).registrarResultado(any(), any());
    }

    @Test
    void seguimientoActualizaServicioSinSolicitarConsentimiento() {
        Cita cita = citaAtendida();
        Caso caso = new Caso();
        caso.setId(10L);
        caso.setCita(cita);
        Atencion atencion = new Atencion();
        atencion.setId(20L);
        atencion.setCaso(caso);
        atencion.setCita(cita);
        TipoServicio servicio = new TipoServicio();
        servicio.setId(3);

        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("profesional", "test", List.of()));
        when(usuarioRepository.findByEmail("profesional")).thenReturn(Optional.of(new Usuario()));
        when(casoRepository.findById(10L)).thenReturn(Optional.of(caso));
        when(citaRepository.findById(1L)).thenReturn(Optional.of(cita));
        when(atencionRepository.findById(20L)).thenReturn(Optional.of(atencion));
        when(tipoServicioRepository.findById(3)).thenReturn(Optional.of(servicio));
        PestanaRegistroAtencionRequest request = new PestanaRegistroAtencionRequest();
        request.setCasoId(10L);
        request.setCitaId(1L);
        request.setIdAtencion(20L);
        request.setIdTipoServicio(3);

        atencionService.registrarPestanaAtencion(request);
        assertEquals(servicio, atencion.getTipoServicio());
        verify(casoService, never()).registrarPestanaDatosPersona(any());
        verify(archivoConsentimientoRepository, never()).save(any());
    }

    @Test
    void guardaConsentimientoDeAcuerdosSeparadoDelInicial() {
        Atencion atencion = new Atencion();
        atencion.setId(20L);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("profesional", "test", List.of()));
        when(usuarioRepository.findByEmail("profesional")).thenReturn(Optional.of(new Usuario()));
        when(atencionRepository.findById(20L)).thenReturn(Optional.of(atencion));
        PestanaAcuerdosRequest request = new PestanaAcuerdosRequest();
        request.setIdAtencion(20L);
        request.setArchivoConsentimientoNombre("acuerdos.pdf");
        request.setArchivoConsentimientoTipo("application/pdf");
        request.setArchivoConsentimientoContenido("cGRm");

        atencionService.registrarPestanaAcuerdos(request);
        ArgumentCaptor<ArchivoConsentimiento> archivo = ArgumentCaptor.forClass(ArchivoConsentimiento.class);
        verify(archivoConsentimientoRepository).save(archivo.capture());
        assertEquals("ACUERDOS", archivo.getValue().getTipo());
        assertEquals("acuerdos.pdf", archivo.getValue().getNombre());
    }

    private PestanaRegistroAtencionRequest nuevaPrimeraAtencion() {
        PestanaRegistroAtencionRequest request = new PestanaRegistroAtencionRequest();
        request.setCitaId(1L);
        request.setDatosPersona(new PestanaDatosPersonaRequest());
        request.setDatosComplementarios(new PestanaDatosComplementariosRequest());
        PestanaDocumentacionRequest documentacion = new PestanaDocumentacionRequest();
        documentacion.setViolenciabasadagenero(false);
        request.setDocumentacionCaso(documentacion);
        return request;
    }

    private Cita citaAtendida() {
        SolicitudAtencion solicitud = new SolicitudAtencion();
        solicitud.setId(2L);
        EstadoCita estado = new EstadoCita();
        estado.setId(EstadoCitaEnum.ATENDIDA.getId());
        Cita cita = new Cita();
        cita.setId(1L);
        cita.setSolicitudAtencion(solicitud);
        cita.setEstadoCita(estado);
        return cita;
    }
}
