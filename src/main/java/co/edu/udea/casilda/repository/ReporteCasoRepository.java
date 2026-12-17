package co.edu.udea.casilda.repository;

import co.edu.udea.casilda.model.entity.ReporteCaso;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

/**
 * Repositorio para gestionar reportes iniciales de caso.
 */
@Repository
public interface ReporteCasoRepository extends JpaRepository<ReporteCaso, Long> {

    /**
     * Busca un reporte por su código público.
     */
    Optional<ReporteCaso> findByCodigo(String codigo);

    /**
     * El mismo reporte bloqueado hasta el final de la transacción, para que dos conversiones a solicitud a la vez
     * no creen dos solicitudes.
     */
    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @org.springframework.data.jpa.repository.Query("select r from ReporteCaso r where r.codigo = :codigo")
    Optional<ReporteCaso> bloquearPorCodigo(@org.springframework.data.repository.query.Param("codigo") String codigo);

    /**
     * Comprueba si un código público ya está en uso.
     */
    boolean existsByCodigo(String codigo);

    /** Todos los que no se remitieron a Línea Alma. */
    @org.springframework.data.jpa.repository.Query(
            "select r from ReporteCaso r where coalesce(r.remitidoLineaAlma, false) = false")
    org.springframework.data.domain.Page<ReporteCaso> findNoRemitidos(
            org.springframework.data.domain.Pageable pageable);

    /** Mismo criterio que {@code ReporteCaso#tieneDatosCompletos()}. */
    @org.springframework.data.jpa.repository.Query("""
            select r from ReporteCaso r where coalesce(r.remitidoLineaAlma, false) = false and r.tipoDocumento is not null
            and r.numeroDocumento is not null
            and r.victimaPrimerNombre is not null and r.victimaPrimerApellido is not null""")
    org.springframework.data.domain.Page<ReporteCaso> findConDatosCompletos(
            org.springframework.data.domain.Pageable pageable);

    @org.springframework.data.jpa.repository.Query("""
            select r from ReporteCaso r where coalesce(r.remitidoLineaAlma, false) = false and (r.tipoDocumento is null
            or r.numeroDocumento is null
            or r.victimaPrimerNombre is null or r.victimaPrimerApellido is null)""")
    org.springframework.data.domain.Page<ReporteCaso> findSinDatosCompletos(
            org.springframework.data.domain.Pageable pageable);

    /** Reportes de una persona autenticada (HU-04), por el correo de su cuenta. */
    org.springframework.data.domain.Page<ReporteCaso> findByUsuarioEmailIgnoreCase(
            String email, org.springframework.data.domain.Pageable pageable);

    Optional<ReporteCaso> findByCodigoAndUsuarioEmailIgnoreCase(String codigo, String email);
}
