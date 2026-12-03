package co.edu.udea.casilda.service;

import co.edu.udea.casilda.dto.request.CompromisoNarrativoRequest;
import co.edu.udea.casilda.model.entity.CompromisoNarrativo;
import co.edu.udea.casilda.repository.CompromisoNarrativoRepository;
import co.edu.udea.casilda.repository.GrupoProfesionalRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CompromisoNarrativoTest {
    @Mock private CompromisoNarrativoRepository repository;
    @Mock private GrupoProfesionalRepository grupos;
    @InjectMocks private CompromisoService service;

    @Test
    void guardaDosCompromisosDelMismoResponsableSinUsarTiposFicticios() {
        CompromisoNarrativoRequest primero = solicitud("PERSONA", "Primer compromiso");
        CompromisoNarrativoRequest segundo = solicitud("PERSONA", "Segundo compromiso");
        service.guardarNarrativos(7L, List.of(primero, segundo));
        verify(repository).save(argThat(c -> c.getId().equals(primero.getId())
                && c.getIdAtencion().equals(7L) && c.getDescripcion().equals("Primer compromiso")));
        verify(repository).save(argThat(c -> c.getId().equals(segundo.getId())
                && c.getDescripcion().equals("Segundo compromiso")));
    }

    @Test
    void impideReutilizarUnIdentificadorDeOtraAtencion() {
        CompromisoNarrativoRequest solicitud = solicitud("PROFESIONAL", "Compromiso");
        solicitud.setIdGrupoProfesional(3);
        CompromisoNarrativo existente = new CompromisoNarrativo();
        existente.setId(solicitud.getId());
        existente.setIdAtencion(8L);
        when(grupos.existsById(3)).thenReturn(true);
        when(repository.findById(solicitud.getId())).thenReturn(Optional.of(existente));
        assertThrows(IllegalArgumentException.class, () -> service.guardarNarrativos(7L, List.of(solicitud)));
    }

    private CompromisoNarrativoRequest solicitud(String responsable, String descripcion) {
        CompromisoNarrativoRequest req = new CompromisoNarrativoRequest();
        req.setId(UUID.randomUUID());
        req.setResponsable(responsable);
        req.setDescripcion(descripcion);
        req.setFechaCompromiso(LocalDateTime.of(2026, 12, 3, 0, 0));
        return req;
    }
}
