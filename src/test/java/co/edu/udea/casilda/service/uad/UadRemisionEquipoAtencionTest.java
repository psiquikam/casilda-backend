package co.edu.udea.casilda.service.uad;

import co.edu.udea.casilda.model.entity.SolicitudAtencion;
import co.edu.udea.casilda.model.entity.uad.UadNoticia;
import co.edu.udea.casilda.model.enums.uad.ActorRuta;
import co.edu.udea.casilda.model.enums.uad.TipoOrigenNoticia;
import co.edu.udea.casilda.repository.uad.UadEventoRepository;
import co.edu.udea.casilda.repository.uad.UadNoticiaRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UadRemisionEquipoAtencionTest {

    @Mock private UadNoticiaRepository noticiaRepository;
    @Mock private UadEventoRepository eventoRepository;
    @Mock private UadConsecutivoService consecutivos;
    @InjectMocks private UadRadicacionService service;

    private static SolicitudAtencion solicitud() {
        SolicitudAtencion s = new SolicitudAtencion();
        s.setId(7L);
        s.setDescripcionHechos("Relato de prueba");
        return s;
    }

    @Test
    void creaLaNoticiaConElActorYElCaso() {
        when(noticiaRepository.findByReferenciaOrigen("EA-SOL-7")).thenReturn(Optional.empty());

        service.crearNdiDeSolicitud(solicitud(), "CAS-1");

        ArgumentCaptor<UadNoticia> guardada = ArgumentCaptor.forClass(UadNoticia.class);
        verify(noticiaRepository).save(guardada.capture());
        assertEquals(TipoOrigenNoticia.REMISION_ACTOR, guardada.getValue().getOrigenTipo());
        assertEquals(ActorRuta.EQUIPO_ATENCION, guardada.getValue().getActorRemitente());
        assertEquals("CAS-1", guardada.getValue().getCasoId());
        assertEquals("Relato de prueba", guardada.getValue().getDescripcionHechos());
    }

    @Test
    void noRepiteLaNoticiaDeUnaSolicitudYaRemitida() {
        UadNoticia existente = new UadNoticia();
        when(noticiaRepository.findByReferenciaOrigen("EA-SOL-7")).thenReturn(Optional.of(existente));

        service.crearNdiDeSolicitud(solicitud(), "CAS-1");

        verify(noticiaRepository, never()).save(any());
        assertEquals("CAS-1", existente.getCasoId());
    }
}
