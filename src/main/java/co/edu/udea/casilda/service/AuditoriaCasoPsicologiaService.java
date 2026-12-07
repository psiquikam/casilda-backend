package co.edu.udea.casilda.service;

import co.edu.udea.casilda.model.entity.CasoPsicologia;
import co.edu.udea.casilda.model.entity.EventoCasoPsicologia;
import co.edu.udea.casilda.model.entity.Usuario;
import co.edu.udea.casilda.repository.EventoCasoPsicologiaRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

@Service
@RequiredArgsConstructor
public class AuditoriaCasoPsicologiaService {
    private final EventoCasoPsicologiaRepository eventos;

    @Transactional
    public void registrar(CasoPsicologia caso, Usuario usuario, String accion, String detalle, Instant fecha) {
        EventoCasoPsicologia evento = new EventoCasoPsicologia();
        evento.setCaso(caso);
        evento.setUsuario(usuario);
        evento.setAccion(accion);
        evento.setDetalle(detalle);
        evento.setFecha(fecha);
        eventos.save(evento);
    }
}
