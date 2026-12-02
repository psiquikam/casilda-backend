package co.edu.udea.casilda.integration;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.FileSystemResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;

import javax.sql.DataSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MigracionAlmaAphIntegrationTest extends IntegrationTestBase {
    @Autowired private DataSource dataSource;
    @Autowired private JdbcTemplate jdbc;

    @Test
    void migracionConsolidadaEsIdempotenteYConservaPermisosDelFeature() {
        ResourceDatabasePopulator migracion =
                new ResourceDatabasePopulator(new FileSystemResource("database/migration_alma_aph.sql"));

        migracion.execute(dataSource);
        int rolesDespuesDePrimeraEjecucion = contar("SELECT COUNT(*) FROM rol WHERE codigo IN "
                + "('TECNICO_APH', 'ALMA_COORDINACION')");
        int endpointsDespuesDePrimeraEjecucion = contar("SELECT COUNT(*) FROM endpoint "
                + "WHERE path LIKE '/alma/%'");
        int permisosAuditoriaDespuesDePrimeraEjecucion = contar("""
                SELECT COUNT(*)
                FROM endpointrole er
                JOIN endpoint e ON e.id = er.idendpoint
                JOIN rol r ON r.id = er.idrol
                WHERE e.path = '/alma/auditoria'
                  AND e.http_method = 'GET'
                  AND r.codigo IN ('ADMIN', 'ALMA_COORDINACION')
                """);

        migracion.execute(dataSource);

        assertEquals(2, rolesDespuesDePrimeraEjecucion);
        assertEquals(18, endpointsDespuesDePrimeraEjecucion);
        assertEquals(2, permisosAuditoriaDespuesDePrimeraEjecucion);
        assertEquals(rolesDespuesDePrimeraEjecucion,
                contar("SELECT COUNT(*) FROM rol WHERE codigo IN ('TECNICO_APH', 'ALMA_COORDINACION')"));
        assertEquals(endpointsDespuesDePrimeraEjecucion,
                contar("SELECT COUNT(*) FROM endpoint WHERE path LIKE '/alma/%'"));
        assertEquals(permisosAuditoriaDespuesDePrimeraEjecucion, contar("""
                SELECT COUNT(*)
                FROM endpointrole er
                JOIN endpoint e ON e.id = er.idendpoint
                JOIN rol r ON r.id = er.idrol
                WHERE e.path = '/alma/auditoria'
                  AND e.http_method = 'GET'
                  AND r.codigo IN ('ADMIN', 'ALMA_COORDINACION')
                """));
    }

    @Test
    void migracionAgregaIndicadorDePeligroYConservaElValorDeAtencionesPrevias() {
        jdbc.execute("ALTER TABLE atencionalmaaph DROP COLUMN IF EXISTS peligroinminenteomisiontriaje");
        jdbc.update("""
                INSERT INTO atencionalmaaph
                    (codigo,version,estado,justificacionomisiontriaje,datos,fecha_creacion,fecha_actualizacion)
                VALUES ('ALMA-2026-987653',1,'EN_GESTION_APH','Justificación histórica',
                        '{"persona":{}}'::jsonb,now(),now())
                """);

        new ResourceDatabasePopulator(new FileSystemResource("database/migration_alma_aph.sql"))
                .execute(dataSource);

        assertTrue(jdbc.queryForObject("""
                SELECT peligroinminenteomisiontriaje
                FROM atencionalmaaph WHERE codigo='ALMA-2026-987653'
                """, Boolean.class));
        jdbc.update("DELETE FROM atencionalmaaph WHERE codigo='ALMA-2026-987653'");
    }

    @Test
    void migracionDeTiposDeIdentificacionEsIdempotente() {
        ResourceDatabasePopulator migracion =
                new ResourceDatabasePopulator(new FileSystemResource("database/update_tipos_identificacion.sql"));

        migracion.execute(dataSource);
        migracion.execute(dataSource);

        assertEquals(4, contar("""
                SELECT COUNT(*) FROM tipoidentificacion
                WHERE codigo IN ('RC','PEP','SC','CD') AND activo = true
                """));
    }

    private int contar(String sql) {
        return jdbc.queryForObject(sql, Integer.class);
    }
}
