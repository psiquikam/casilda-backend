package co.edu.udea.casilda.repository.uad;

import co.edu.udea.casilda.model.entity.uad.UadNoticia;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface UadNoticiaRepository extends JpaRepository<UadNoticia, UUID>, JpaSpecificationExecutor<UadNoticia> {

    Optional<UadNoticia> findByReporteCasoId(Long reporteCasoId);

    Optional<UadNoticia> findByReferenciaOrigen(String referenciaOrigen);

    /** «Mis reportes»: noticias cuyo reporte de origen radicó este usuario. El dueño se filtra en la consulta. */
    Page<UadNoticia> findByReporteCasoUsuarioId(Long usuarioId, Pageable pageable);

    Optional<UadNoticia> findByReporteCasoCodigoAndReporteCasoUsuarioId(String codigo, Long usuarioId);

    /** Noticias admitidas cuyo reporte de origen tiene el documento dado (consulta de casos asociados). */
    List<UadNoticia> findByReporteCasoNumeroDocumentoAndCasoIdIsNotNull(String numeroDocumento);

    /** Noticias admitidas en estas gestiones UAD (consecutivos y evidencias del caso). */
    List<UadNoticia> findByCasoUadIdInOrderByFechaRecepcionAsc(Collection<UUID> casoUadIds);
}
