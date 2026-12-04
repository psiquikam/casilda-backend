package co.edu.udea.casilda.service;

import co.edu.udea.casilda.exception.AtencionAlmaException;
import co.edu.udea.casilda.model.entity.AtencionAlmaAph;
import co.edu.udea.casilda.model.entity.Caso;
import co.edu.udea.casilda.model.entity.CasoPsicologia;
import co.edu.udea.casilda.model.entity.DerivacionInternaAlma;
import co.edu.udea.casilda.model.entity.EventoCasoPsicologia;
import co.edu.udea.casilda.model.entity.RutaExternaAlma;
import co.edu.udea.casilda.model.entity.Usuario;
import co.edu.udea.casilda.repository.CasoPsicologiaRepository;
import co.edu.udea.casilda.repository.CasoRepository;
import co.edu.udea.casilda.repository.EventoCasoPsicologiaRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.Instant;
import java.util.Map;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class ContextoRemisionAlmaService {
    private final AtencionAlmaService atenciones;
    private final CasoRepository casos;
    private final AuditoriaCasoService auditoriaCaso;
    private final CasoPsicologiaRepository casosPsicologia;
    private final EventoCasoPsicologiaRepository eventosPsicologia;

    record Contexto(AtencionAlmaAph atencion, CasoPsicologia casoPsicologia, Caso caso, String codigo) {
        Long idCasoPsicologia() {
            return casoPsicologia == null ? null : casoPsicologia.getId();
        }

        void asociar(DerivacionInternaAlma derivacion) {
            derivacion.setAtencion(atencion);
            derivacion.setIdCasoPsicologia(idCasoPsicologia());
            derivacion.setCodigoCasoPsicologia(casoPsicologia == null ? null : codigo);
            derivacion.setCaso(caso);
        }

        void asociar(RutaExternaAlma ruta) {
            ruta.setAtencion(atencion);
            ruta.setIdCasoPsicologia(idCasoPsicologia());
            ruta.setCodigoCasoPsicologia(casoPsicologia == null ? null : codigo);
            ruta.setCaso(caso);
        }
    }

    Contexto resolver(String tipo, String codigo, Authentication auth, boolean bloquear) {
        if (!Set.of("ATENCION_APH", "CASO").contains(tipo == null ? "" : tipo)) {
            throw atenciones.validacion(Map.of("tipoContexto", "Seleccione una atención APH o un caso."));
        }
        if (!StringUtils.hasText(codigo)) {
            throw atenciones.validacion(Map.of("idContexto", "Indique el contexto."));
        }
        if ("ATENCION_APH".equals(tipo)) {
            AtencionAlmaAph atencion = atenciones.buscar(codigo, bloquear);
            boolean psicologia = tieneRol(auth, "PROFESIONAL") && atencion.getFechaDerivacion() != null;
            if (!psicologia && !atenciones.puedeConsultarRutas(atencion, auth)) {
                throw denegado();
            }
            if (bloquear) {
                atenciones.verificarAbiertaParaRutas(atencion);
            }
            return new Contexto(atencion, null, null, codigo);
        }
        if (!tieneRol(auth, "ADMIN") && !tieneRol(auth, "PROFESIONAL")) {
            throw denegado();
        }
        var propio = bloquear ? casosPsicologia.findWithLockByCodigo(codigo) : casosPsicologia.findByCodigo(codigo);
        var legado = bloquear ? casos.findByCodigoForUpdate(codigo) : casos.findByCodigo(codigo);
        if (propio.isPresent() && legado.isPresent()) {
            throw new IllegalStateException("El código de caso existe en dos tablas");
        }
        if (propio.isEmpty() && legado.isEmpty()) {
            throw new AtencionAlmaException(HttpStatus.NOT_FOUND, "CASO_NO_ENCONTRADO",
                    "No se encontró el caso.", Map.of());
        }
        return new Contexto(null, propio.orElse(null), legado.orElse(null), codigo);
    }

    void registrarEvento(Contexto contexto, Authentication auth, String accion, Instant fecha) {
        Usuario actor = atenciones.usuario(auth);
        if (contexto.atencion() != null) {
            atenciones.registrarEvento(contexto.atencion(), actor, accion, fecha);
        } else if (contexto.casoPsicologia() != null) {
            EventoCasoPsicologia evento = new EventoCasoPsicologia();
            evento.setCaso(contexto.casoPsicologia());
            evento.setUsuario(actor);
            evento.setAccion(accion);
            evento.setDetalle("Se registró una acción sobre las remisiones del caso.");
            evento.setFecha(fecha);
            eventosPsicologia.save(evento);
        } else {
            auditoriaCaso.registrar(contexto.caso(), actor, accion,
                    "Se registró una acción sobre las remisiones del caso.");
        }
    }

    private boolean tieneRol(Authentication auth, String rol) {
        return auth.getAuthorities().stream().anyMatch(a -> a.getAuthority().equals("ROLE_" + rol));
    }

    private AtencionAlmaException denegado() {
        return new AtencionAlmaException(HttpStatus.FORBIDDEN, "ACCESO_DENEGADO",
                "No tiene acceso a este contexto.", Map.of());
    }
}
