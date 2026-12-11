package co.edu.udea.casilda.service.seguridad;

import co.edu.udea.casilda.exception.LimiteConsultasException;
import co.edu.udea.casilda.model.entity.Usuario;
import co.edu.udea.casilda.model.enums.seguridad.AccionEventoSeguridad;
import co.edu.udea.casilda.repository.UsuarioRepository;
import co.edu.udea.casilda.service.SolicitudAcceso;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Búsqueda de personas desde SPyB (D5): deja constancia de quién consultó qué documento y limita la tasa por
 * usuario. No aplica al Equipo de Atención. Corre en su propia transacción para que la constancia quede aunque
 * la búsqueda termine en 404.
 */
@Service
@RequiredArgsConstructor
public class ConsultaPersonaSeguridadService {

    private final SeguridadUsuarioActual usuarioActual;
    private final HistorialSeguridadService historial;
    private final UsuarioRepository usuarios;
    private final JdbcTemplate jdbc;

    @Value("${app.seguridad.consulta-personas.limite:30}")
    private int limite;

    @Value("${app.seguridad.consulta-personas.ventana-minutos:1}")
    private int ventanaMinutos;

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void registrarSiAplica(final String numeroDocumento, final Integer tipoDocumentoId) {
        if (!SolicitudAcceso.soloPropias()) {
            return;
        }
        usuarioActual.spyb().ifPresent(actor -> {
            final Long idUsuario = usuarios.findByEmailIgnoreCase(actor.email()).map(Usuario::getId)
                    .orElseThrow(() -> new IllegalStateException("Usuario de la sesión no encontrado."));
            consumir(idUsuario);
            historial.registrar("CONSULTA-PERSONA", actor.nombre(), AccionEventoSeguridad.CONSULTA_PERSONA,
                    "Tipo de documento " + (tipoDocumentoId == null ? "sin indicar" : tipoDocumentoId)
                            + ", documento " + numeroDocumento + ".", null);
        });
    }

    private void consumir(final Long idUsuario) {
        if (limite < 1 || ventanaMinutos < 1) {
            throw new IllegalStateException("Configuración inválida del límite de consultas de personas.");
        }
        final int actualizados = jdbc.update("""
                INSERT INTO limiteconsultaseguridad (idusuario, inicio, cantidad)
                VALUES (?, clock_timestamp(), 1)
                ON CONFLICT (idusuario) DO UPDATE
                SET inicio = CASE WHEN limiteconsultaseguridad.inicio <= clock_timestamp() - (? * interval '1 minute')
                                  THEN clock_timestamp() ELSE limiteconsultaseguridad.inicio END,
                    cantidad = CASE WHEN limiteconsultaseguridad.inicio <= clock_timestamp() - (? * interval '1 minute')
                                    THEN 1 ELSE limiteconsultaseguridad.cantidad + 1 END
                WHERE limiteconsultaseguridad.inicio <= clock_timestamp() - (? * interval '1 minute')
                   OR limiteconsultaseguridad.cantidad < ?
                """, idUsuario, ventanaMinutos, ventanaMinutos, ventanaMinutos, limite);
        if (actualizados == 0) {
            throw new LimiteConsultasException("Se alcanzó el límite de consultas de personas. Intente más tarde.");
        }
    }
}
