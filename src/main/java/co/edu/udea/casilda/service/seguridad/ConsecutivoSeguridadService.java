package co.edu.udea.casilda.service.seguridad;

import co.edu.udea.casilda.model.entity.seguridad.ConsecutivoSeguridad;
import co.edu.udea.casilda.repository.seguridad.ConsecutivoSeguridadRepository;
import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Year;
import java.time.ZoneId;

/**
 * Consecutivos {@code PREFIJO-AAAA-NNNNN} con contador por prefijo y año (CA-01). La fila se crea con
 * {@code ON CONFLICT DO NOTHING} y se lee con bloqueo, así que dos registros simultáneos nunca comparten número.
 */
@Service
@RequiredArgsConstructor
public class ConsecutivoSeguridadService {

    public static final String REGISTRO = "SPB";

    private static final ZoneId BOGOTA = ZoneId.of("America/Bogota");

    private final ConsecutivoSeguridadRepository repository;
    private final EntityManager entityManager;

    @Transactional(propagation = Propagation.MANDATORY)
    public String siguiente(final String prefijo) {
        final int anio = Year.now(BOGOTA).getValue();
        final String clave = prefijo + "-" + anio;
        entityManager.createNativeQuery("""
                        INSERT INTO consecutivoseguridad (clave, ultimo, created_at, created_by)
                        VALUES (:clave, 0, CURRENT_TIMESTAMP, 'SYSTEM')
                        ON CONFLICT (clave) DO NOTHING""")
                .setParameter("clave", clave)
                .executeUpdate();
        final ConsecutivoSeguridad contador = repository.findForUpdate(clave)
                .orElseThrow(() -> new IllegalStateException("No se pudo reservar el consecutivo " + clave));
        contador.setUltimo(contador.getUltimo() + 1);
        return "%s-%05d".formatted(clave, contador.getUltimo());
    }
}
