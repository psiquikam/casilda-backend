package co.edu.udea.casilda.service;

import co.edu.udea.casilda.dto.request.CancelarCitaRequest;
import co.edu.udea.casilda.dto.request.ProgramarCitaSeguimientoRequest;
import co.edu.udea.casilda.dto.request.RegistrarResultadoCitaRequest;
import co.edu.udea.casilda.dto.request.ReprogramarCitaRequest;
import co.edu.udea.casilda.dto.response.CitaResponse;
import co.edu.udea.casilda.model.entity.Caso;
import co.edu.udea.casilda.model.entity.Cita;
import co.edu.udea.casilda.model.entity.EstadoCita;
import co.edu.udea.casilda.model.entity.Persona;
import co.edu.udea.casilda.model.entity.SolicitudAtencion;
import co.edu.udea.casilda.model.enums.EstadoCitaEnum;
import co.edu.udea.casilda.repository.CasoRepository;
import co.edu.udea.casilda.repository.CitaRepository;
import co.edu.udea.casilda.repository.EstadoCitaRepository;
import co.edu.udea.casilda.repository.MotivoEstadoCitaRepository;
import co.edu.udea.casilda.repository.UsuarioRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import java.util.TimeZone;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CitaServiceTest {
    private static final ZoneId ZONA_BOGOTA = ZoneId.of("America/Bogota");
    @Mock private CitaRepository citaRepository;
    @Mock private CasoRepository casoRepository;
    @Mock private EstadoCitaRepository estadoCitaRepository;
    @Mock private MotivoEstadoCitaRepository motivoEstadoCitaRepository;
    @Mock private UsuarioRepository usuarioRepository;
    @InjectMocks private CitaService service;

    @BeforeEach
    void configurarZonaHoraria() {
        service.configurarZonaHoraria("America/Bogota");
    }

    @Test
    void noPermiteCambiarCitasEnEstadoFinal() {
        Cita cita = new Cita();
        cita.setFecha(LocalDateTime.now().plusDays(1));
        when(citaRepository.findById(1L)).thenReturn(Optional.of(cita));
        RegistrarResultadoCitaRequest resultado = new RegistrarResultadoCitaRequest();
        resultado.setResultado("INASISTENCIA");

        for (EstadoCitaEnum estado : List.of(EstadoCitaEnum.ATENDIDA, EstadoCitaEnum.INASISTENCIA, EstadoCitaEnum.CANCELADA)) {
            cita.setEstadoCita(new EstadoCita(estado.getId(), estado.getNombre()));
            assertThrows(IllegalArgumentException.class, () -> service.registrarResultado(1L, resultado));
            assertThrows(IllegalArgumentException.class, () -> service.reprogramar(1L, new ReprogramarCitaRequest()));
            assertThrows(IllegalArgumentException.class, () -> service.cancelar(1L, new CancelarCitaRequest()));
        }
        verify(citaRepository, never()).save(any());
    }

    @Test
    void rechazaResultadosAntesDeLaHoraProgramada() {
        Cita cita = new Cita();
        cita.setEstadoCita(new EstadoCita(1, "Programada"));
        cita.setFecha(LocalDateTime.now(ZONA_BOGOTA).plusHours(1));
        when(citaRepository.findById(1L)).thenReturn(Optional.of(cita));
        RegistrarResultadoCitaRequest resultado = new RegistrarResultadoCitaRequest();
        resultado.setResultado("ATENDIDA");
        assertThrows(IllegalArgumentException.class, () -> service.registrarResultado(1L, resultado));
        resultado.setResultado("INASISTENCIA");
        assertThrows(IllegalArgumentException.class, () -> service.registrarResultado(1L, resultado));
        verify(citaRepository, never()).save(any());
    }

    @Test
    void registraResultadoCuandoLaCitaPendienteYaOcurrio() {
        Cita cita = cita(1L);
        cita.setEstadoCita(new EstadoCita(3, "Reprogramada"));
        cita.setFecha(LocalDateTime.now(ZONA_BOGOTA).minusMinutes(1));
        when(citaRepository.findById(1L)).thenReturn(Optional.of(cita));
        when(estadoCitaRepository.findById(5)).thenReturn(Optional.of(new EstadoCita(5, "Inasistencia")));
        when(citaRepository.save(cita)).thenReturn(cita);
        RegistrarResultadoCitaRequest resultado = new RegistrarResultadoCitaRequest();
        resultado.setResultado("INASISTENCIA");

        assertEquals(5, service.registrarResultado(1L, resultado).getIdEstadoCita());
        verify(citaRepository).save(cita);
    }

    @Test
    void reprogramaCitaVencidaSiLaNuevaFechaEsFutura() {
        Cita cita = cita(1L);
        cita.setEstadoCita(new EstadoCita(1, "Programada"));
        cita.setFecha(LocalDateTime.now().minusDays(1));
        when(citaRepository.findById(1L)).thenReturn(Optional.of(cita));
        when(estadoCitaRepository.findById(3)).thenReturn(Optional.of(new EstadoCita(3, "Reprogramada")));
        when(citaRepository.save(cita)).thenReturn(cita);
        ReprogramarCitaRequest request = new ReprogramarCitaRequest();
        request.setFechaCita(LocalDateTime.now().plusDays(2).toLocalDate().toString());
        request.setHoraCita("10:30");

        CitaResponse respuesta = service.reprogramar(1L, request);

        assertEquals(3, respuesta.getIdEstadoCita());
        assertTrue(cita.getFecha().isAfter(LocalDateTime.now(ZONA_BOGOTA)));
        verify(citaRepository).save(cita);
    }

    @Test
    void noPermiteReprogramarSiLaNuevaFechaNoEsFutura() {
        Cita cita = cita(1L);
        cita.setEstadoCita(new EstadoCita(3, "Reprogramada"));
        when(citaRepository.findById(1L)).thenReturn(Optional.of(cita));
        ReprogramarCitaRequest request = new ReprogramarCitaRequest();
        request.setFechaCita(LocalDateTime.now().minusDays(1).toLocalDate().toString());
        request.setHoraCita("10:30");

        assertThrows(IllegalArgumentException.class, () -> service.reprogramar(1L, request));
        verify(citaRepository, never()).save(any());
    }

    @Test
    void validaLasCitasConHoraDeBogotaAunqueElServidorEsteEnUtc() {
        TimeZone zonaOriginal = TimeZone.getDefault();
        TimeZone.setDefault(TimeZone.getTimeZone("UTC"));
        try {
            Cita cita = cita(1L);
            LocalDateTime futura = LocalDateTime.now(ZONA_BOGOTA).plusMinutes(10).withSecond(0).withNano(0);
            cita.setFecha(futura);
            when(citaRepository.findById(1L)).thenReturn(Optional.of(cita));
            RegistrarResultadoCitaRequest resultado = new RegistrarResultadoCitaRequest();
            resultado.setResultado("INASISTENCIA");
            assertThrows(IllegalArgumentException.class, () -> service.registrarResultado(1L, resultado));

            ReprogramarCitaRequest request = new ReprogramarCitaRequest();
            request.setFechaCita(futura.toLocalDate().toString());
            request.setHoraCita(futura.toLocalTime().toString());
            new ApplicationContextRunner()
                    .withInitializer(new ConfigDataApplicationContextInitializer())
                    .withPropertyValues("CASILDA_EQUIPO_ATENCION_ZONA_HORARIA=UTC")
                    .withBean(CitaService.class, () -> service)
                    .run(context -> {
                        assertEquals("UTC", context.getEnvironment().getProperty("app.equipo-atencion.zona-horaria"));
                        assertThrows(IllegalArgumentException.class, () -> context.getBean(CitaService.class).reprogramar(1L, request));
                    });
            service.configurarZonaHoraria("America/Bogota");
            when(estadoCitaRepository.findById(3)).thenReturn(Optional.of(new EstadoCita(3, "Reprogramada")));
            when(citaRepository.save(cita)).thenReturn(cita);
            assertEquals(3, service.reprogramar(1L, request).getIdEstadoCita());
        } finally {
            TimeZone.setDefault(zonaOriginal);
        }
    }

    @Test
    void programaSeguimientoFuturoDeBogotaConServidorEnUtc() {
        TimeZone zonaOriginal = TimeZone.getDefault();
        TimeZone.setDefault(TimeZone.getTimeZone("UTC"));
        try {
            Caso caso = new Caso();
            caso.setId(5L);
            caso.setCodigo("CAS-5");
            caso.setCita(cita(1L));
            when(casoRepository.findById(5L)).thenReturn(Optional.of(caso));
            when(estadoCitaRepository.findById(1)).thenReturn(Optional.of(new EstadoCita(1, "Programada")));
            when(citaRepository.save(any(Cita.class))).thenAnswer(invocacion -> {
                Cita cita = invocacion.getArgument(0);
                cita.setId(2L);
                return cita;
            });
            LocalDateTime futura = LocalDateTime.now(ZONA_BOGOTA).plusMinutes(10).withSecond(0).withNano(0);
            ProgramarCitaSeguimientoRequest request = new ProgramarCitaSeguimientoRequest();
            request.setFechaCita(futura.toLocalDate().toString());
            request.setHoraCita(futura.toLocalTime().toString());
            assertEquals(1, service.programarSeguimiento(5L, request).getIdEstadoCita());
        } finally {
            TimeZone.setDefault(zonaOriginal);
        }
    }

    @Test
    void solicitaAlRepositorioElOrdenDeBandejaDeCitas() {
        when(citaRepository.findParaTabla(
                isNull(), isNull(), anyList(), any(Pageable.class)))
                .thenReturn(Page.empty());

        service.listarCitasPaginadas(0, 10, null, null);

        verify(citaRepository).findParaTabla(
                isNull(),
                isNull(),
                eq(List.of(EstadoCitaEnum.PROGRAMADA.getId(), EstadoCitaEnum.REPROGRAMADA.getId())),
                any(Pageable.class));
    }

    @Test
    void indicaCasoExistenteAunqueLaCitaSeaAnteriorAlCaso() {
        Cita citaAnterior = cita(1L);
        Cita inicial = cita(2L);
        Caso caso = new Caso();
        caso.setId(5L);
        caso.setCodigo("CAS-5");
        caso.setCita(inicial);
        when(citaRepository.findAll()).thenReturn(List.of(citaAnterior, inicial));
        when(casoRepository.findFirstByCitaSolicitudAtencionIdOrderByFechaCreacionAsc(10L))
                .thenReturn(Optional.of(caso));

        List<CitaResponse> respuestas = service.listarTodasLasCitas();
        assertTrue(respuestas.get(0).isSolicitudTieneCaso());
        assertNull(respuestas.get(0).getCasoId());
        assertEquals("INICIAL", respuestas.get(0).getTipoAtencion());
        assertEquals(5L, respuestas.get(1).getCasoId());
        assertEquals("INICIAL", respuestas.get(1).getTipoAtencion());
    }

    private Cita cita(Long id) {
        Persona persona = new Persona();
        persona.setPrimerNombre("Persona");
        persona.setPrimerApellido("Prueba");
        SolicitudAtencion solicitud = new SolicitudAtencion();
        solicitud.setId(10L);
        solicitud.setSolicitante(persona);
        Cita cita = new Cita();
        cita.setId(id);
        cita.setSolicitudAtencion(solicitud);
        cita.setFecha(LocalDateTime.now().minusMinutes(1));
        cita.setEstadoCita(new EstadoCita(1, "Programada"));
        return cita;
    }
}
