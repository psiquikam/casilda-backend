package co.edu.udea.casilda.service.seguridad;

import org.mockito.InOrder;
import co.edu.udea.casilda.model.enums.seguridad.DestinoRemisionSeguridad;
import co.edu.udea.casilda.exception.ConflictoEstadoException;
import co.edu.udea.casilda.dto.request.seguridad.CrearRemisionSeguridadRequest;
import co.edu.udea.casilda.exception.AccesoDenegadoException;
import co.edu.udea.casilda.exception.FieldValidationException;
import co.edu.udea.casilda.model.entity.seguridad.RegistroSeguridad;
import co.edu.udea.casilda.model.enums.seguridad.PerfilSeguridad;
import co.edu.udea.casilda.repository.seguridad.RemisionSeguridadRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.inOrder;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RemisionSeguridadServiceTest {

    @Mock private RemisionSeguridadRepository remisiones;
    @Mock private RegistroSeguridadService registros;
    @Mock private SeguridadUsuarioActual usuarioActual;
    @InjectMocks private RemisionSeguridadService service;

    private static CrearRemisionSeguridadRequest remitirA(String destino) {
        CrearRemisionSeguridadRequest req = new CrearRemisionSeguridadRequest();
        req.setIdRegistroSeguridad(1L);
        req.setDestino(destino);
        req.setMotivo("Motivo de prueba suficiente");
        return req;
    }

    private SeguridadUsuarioActual.Actor actor(PerfilSeguridad perfil) {
        var actor = new SeguridadUsuarioActual.Actor("persona@prueba.test", "Persona", perfil);
        when(usuarioActual.actual()).thenReturn(actor);
        return actor;
    }

    @Test
    void laCentralSoloRemiteALineaAlma() {
        actor(PerfilSeguridad.CENTRAL);

        assertThrows(AccesoDenegadoException.class, () -> service.crear(remitirA("UAD")));
        verify(remisiones, never()).save(any());
    }

    @Test
    void sinAutorizacionNoSeActivaLaRutaVioleta() {
        var actor = actor(PerfilSeguridad.ANALISTA);
        when(registros.visible(1L, actor)).thenReturn(new RegistroSeguridad());

        assertThrows(FieldValidationException.class, () -> service.crear(remitirA("LINEA_ALMA")));
        verify(remisiones, never()).save(any());
    }

    @Test
    void bloqueaLaActuacionAntesDeComprobarSiYaFueRemitida() {
        var actor = actor(PerfilSeguridad.ANALISTA);
        RegistroSeguridad registro = new RegistroSeguridad();
        registro.setId(1L);
        when(registros.visible(1L, actor)).thenReturn(registro);
        when(remisiones.existsByRegistroIdAndDestino(1L, DestinoRemisionSeguridad.UAD)).thenReturn(true);

        assertThrows(ConflictoEstadoException.class, () -> service.crear(remitirA("UAD")));

        InOrder orden = inOrder(remisiones);
        orden.verify(remisiones).bloquearActuacion(1L);
        orden.verify(remisiones).existsByRegistroIdAndDestino(1L, DestinoRemisionSeguridad.UAD);
        verify(remisiones, never()).save(any());
    }
}
