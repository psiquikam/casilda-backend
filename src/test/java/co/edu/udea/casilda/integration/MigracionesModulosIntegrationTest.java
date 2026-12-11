package co.edu.udea.casilda.integration;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.io.FileSystemResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.jdbc.Sql;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import javax.sql.DataSource;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest
@ActiveProfiles("test")
@Sql(scripts = "/sql/integration-seed.sql")
@Testcontainers
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
class MigracionesModulosIntegrationTest {

    @Container
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine")
            .withDatabaseName("casilda")
            .withUsername("test")
            .withPassword("test");

    @DynamicPropertySource
    static void registerDataSourceProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
    }

    @Autowired private DataSource dataSource;
    @Autowired private JdbcTemplate jdbc;

    @Test
    void migracionesDeUadEquipoYAphConservanSusPermisos() throws IOException {
        jdbc.queryForObject("""
                SELECT setval(pg_get_serial_sequence('endpoint', 'id'),
                              (SELECT MAX(id) FROM endpoint), true)
                """, Long.class);

        ResourceDatabasePopulator uad =
                new ResourceDatabasePopulator(new FileSystemResource("database/uad_modulo_entrega1.sql"));
        ResourceDatabasePopulator equipo = new ResourceDatabasePopulator(
                new FileSystemResource("database/update_schema_resultado_cita.sql"),
                new FileSystemResource("database/update_acceso_solicitud_contacto.sql"));
        ResourceDatabasePopulator aph =
                new ResourceDatabasePopulator(new FileSystemResource("database/migration_alma_aph.sql"));
        ResourceDatabasePopulator permisosAtenciones = new ResourceDatabasePopulator(
                new FileSystemResource("database/update_permisos_atenciones_compromisos.sql"));

        List<Map<String, Object>> rolesAlma = null;
        List<Map<String, Object>> endpointsAlma = null;
        List<Map<String, Object>> permisosAlma = null;
        jdbc.update("""
                DELETE FROM endpointrole
                WHERE idendpoint IN (
                    SELECT id FROM endpoint
                    WHERE path IN (
                        '/atenciones/{idAtencion}/compromisos',
                        '/atenciones/{idAtencion}/detalle-pestanas',
                        '/atenciones/{idAtencion}/consentimiento-acuerdos'
                    )
                )
                """);
        jdbc.update("""
                DELETE FROM endpoint
                WHERE path IN (
                    '/atenciones/{idAtencion}/compromisos',
                    '/atenciones/{idAtencion}/detalle-pestanas',
                    '/atenciones/{idAtencion}/consentimiento-acuerdos'
                )
                """);

        for (int i = 0; i < 2; i++) {
            uad.execute(dataSource);
            jdbc.execute(Files.readString(Path.of("database/update_schema_atencion_cita.sql")));
            equipo.execute(dataSource);
            aph.execute(dataSource);
            permisosAtenciones.execute(dataSource);

            assertEquals(1, contar("SELECT COUNT(*) FROM rol WHERE codigo = 'TECNICO_APH' AND activo"));
            assertEquals(1, contar("SELECT COUNT(*) FROM rol WHERE codigo = 'ALMA_COORDINACION' AND activo"));
            assertEquals(1, contar("SELECT COUNT(*) FROM endpoint WHERE path = '/alma/auditoria' "
                    + "AND http_method = 'GET' AND activo AND NOT publico"));
            assertEquals(1, permisos("/alma/auditoria", "GET", "ADMIN"));
            assertEquals(1, permisos("/alma/auditoria", "GET", "ALMA_COORDINACION"));

            List<Map<String, Object>> rolesActuales = jdbc.queryForList("""
                    SELECT id, codigo, nombre, activo FROM rol
                    WHERE codigo IN ('TECNICO_APH', 'ALMA_COORDINACION') ORDER BY codigo
                    """);
            List<Map<String, Object>> endpointsActuales = jdbc.queryForList("""
                    SELECT id, path, http_method, activo, publico FROM endpoint
                    WHERE path LIKE '/alma/%' ORDER BY path, http_method
                    """);
            List<Map<String, Object>> permisosActuales = jdbc.queryForList("""
                    SELECT e.path, e.http_method, r.codigo FROM endpointrole er
                    JOIN endpoint e ON e.id = er.idendpoint
                    JOIN rol r ON r.id = er.idrol
                    WHERE e.path LIKE '/alma/%' ORDER BY e.path, e.http_method, r.codigo
                    """);
            if (i == 0) {
                rolesAlma = rolesActuales;
                endpointsAlma = endpointsActuales;
                permisosAlma = permisosActuales;
            } else {
                assertEquals(rolesAlma, rolesActuales);
                assertEquals(endpointsAlma, endpointsActuales);
                assertEquals(permisosAlma, permisosActuales);
            }
        }

        for (String path : List.of(
                "/atenciones/{idAtencion}/compromisos",
                "/atenciones/{idAtencion}/detalle-pestanas",
                "/atenciones/{idAtencion}/consentimiento-acuerdos"
        )) {
            assertEquals(1, jdbc.queryForObject(
                    "SELECT COUNT(*) FROM endpoint WHERE path = ? AND http_method = 'GET' AND activo AND NOT publico",
                    Integer.class, path));
            for (String rol : List.of("ADMIN", "COORDINADOR", "PROFESIONAL", "REVISOR")) {
                assertEquals(1, permisos(path, "GET", rol));
            }
        }

        assertEquals(1, permisos("/uad/noticias", "GET", "UAD_EQUIPO_3"));
        assertEquals(0, permisos("/uad/noticias", "GET", "UAD_COORDINACION"));
        assertEquals(1, permisos("/maestros/**", "GET", "UAD_EQUIPO_3"));
        assertEquals(1, permisos("/alma/remisiones-aph", "POST", "UAD_EQUIPO_3"));
        assertEquals(1, permisos("/citas/caso/{casoId}/seguimientos", "POST", "PROFESIONAL"));
        assertEquals(0, permisos("/solicitudes/**", "POST", "PROFESIONAL"));
        assertEquals(1, contar("SELECT COUNT(*) FROM information_schema.tables "
                + "WHERE table_schema=current_schema() AND table_name='limitebandejaaph'"));
        assertEquals(1, contar("SELECT COUNT(*) FROM pg_indexes WHERE indexname = 'atencion_cita_unique_idx'"));
        assertEquals(1, contar("SELECT COUNT(*) FROM estadocita WHERE id = 4 AND nombre = 'Atendida'"));
    }

    @Test
    void migracionSpybCreaRolesYPermisosSinDuplicar() {
        jdbc.queryForObject("SELECT setval(pg_get_serial_sequence('endpoint', 'id'), (SELECT MAX(id) FROM endpoint), true)",
                Long.class);
        ResourceDatabasePopulator spyb =
                new ResourceDatabasePopulator(new FileSystemResource("database/update_spyb_registros.sql"));

        for (int i = 0; i < 2; i++) {
            spyb.execute(dataSource);
            for (String rol : List.of("SPB_CENTRAL", "SPB_ANALISTA", "SPB_COORDINACION")) {
                assertEquals(1, contar("SELECT COUNT(*) FROM rol WHERE codigo = '" + rol + "' AND activo"));
                assertEquals(1, permisos("/seguridad/registros", "POST", rol));
                assertEquals(1, permisos("/seguridad/registros/{id}/evidencias/{idEvidencia}", "GET", rol));
                assertEquals(1, permisos("/maestros/**", "GET", rol));
            }
            assertEquals(1, permisos("/seguridad/registros/{id}", "GET", "ADMIN"));
            assertEquals(0, permisos("/seguridad/registros", "GET", "PROFESIONAL"));
            assertEquals(5, contar("SELECT COUNT(*) FROM endpoint WHERE path LIKE '/seguridad/registros%'"));
        }
    }

    @Test
    void migracionSpybSolicitudesVuelveOpcionalElCargoYDaPermisosSinListados() {
        jdbc.queryForObject("SELECT setval(pg_get_serial_sequence('endpoint', 'id'), (SELECT MAX(id) FROM endpoint), true)",
                Long.class);
        jdbc.execute("ALTER TABLE remision ALTER COLUMN idcargo SET NOT NULL");
        ResourceDatabasePopulator spyb =
                new ResourceDatabasePopulator(new FileSystemResource("database/update_spyb_solicitudes.sql"));

        for (int i = 0; i < 2; i++) {
            spyb.execute(dataSource);
            assertEquals("YES", jdbc.queryForObject("""
                    SELECT is_nullable FROM information_schema.columns
                    WHERE table_schema = current_schema() AND table_name = 'remision' AND column_name = 'idcargo'
                    """, String.class));
            for (String rol : List.of("SPB_CENTRAL", "SPB_ANALISTA", "SPB_COORDINACION")) {
                assertEquals(1, permisos("/solicitudes/acompanamiento", "POST", rol));
                assertEquals(1, permisos("/solicitudes/acompanamiento/{id}/evidencias", "POST", rol));
                assertEquals(1, permisos("/personas/**", "GET", rol));
                assertEquals(1, permisos("/seguridad/solicitudes-acompanamiento", "GET", rol));
                assertEquals(0, permisos("/solicitudes/**", "GET", rol));
            }
            assertEquals(1, permisos("/seguridad/solicitudes-acompanamiento/{id}/asignacion", "PATCH", "SPB_CENTRAL"));
            assertEquals(1, permisos("/seguridad/solicitudes-acompanamiento/{id}/asignacion", "PATCH", "SPB_ANALISTA"));
            assertEquals(0, permisos("/seguridad/solicitudes-acompanamiento/{id}/asignacion", "PATCH", "SPB_COORDINACION"));
            assertEquals(1, contar("SELECT COUNT(*) FROM rol WHERE codigo = 'SPB_CENTRAL'"));
        }
    }

    @Test
    void migracionSpybGestionDejaLasDecisionesSoloAlAnalista() {
        jdbc.queryForObject("SELECT setval(pg_get_serial_sequence('endpoint', 'id'), (SELECT MAX(id) FROM endpoint), true)",
                Long.class);
        ResourceDatabasePopulator spyb =
                new ResourceDatabasePopulator(new FileSystemResource("database/update_spyb_gestion.sql"));
        for (int i = 0; i < 2; i++) {
            spyb.execute(dataSource);
            for (String rol : List.of("SPB_ANALISTA", "SPB_COORDINACION", "ADMIN")) {
                assertEquals(1, permisos("/seguridad/analista/bandeja", "GET", rol));
                assertEquals(1, permisos("/seguridad/casos/sugerencias-vinculacion", "GET", rol));
            }
            assertEquals(1, permisos("/seguridad/registros/{id}/observaciones", "POST", "SPB_CENTRAL"));
            for (String ruta : List.of("vincular-caso", "declarar-independiente", "solicitar-subsanacion", "crear-caso")) {
                assertEquals(1, permisos("/seguridad/registros/{id}/" + ruta, "POST", "SPB_ANALISTA"));
                assertEquals(0, permisos("/seguridad/registros/{id}/" + ruta, "POST", "SPB_CENTRAL"));
                assertEquals(0, permisos("/seguridad/registros/{id}/" + ruta, "POST", "SPB_COORDINACION"));
            }
            assertEquals(0, permisos("/seguridad/analista/bandeja", "GET", "SPB_CENTRAL"));
        }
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
    }

    @Test
    void migracionDeTiposDeIdentificacionEsIdempotente() throws IOException {
        String migracion = Files.readString(Path.of("database/update_tipos_identificacion.sql"));
        jdbc.queryForObject("SELECT setval(pg_get_serial_sequence('tipoidentificacion', 'id'), 1, true)", Long.class);
        jdbc.execute(migracion);
        jdbc.execute(migracion);

        assertEquals(4, contar("""
                SELECT COUNT(*) FROM tipoidentificacion
                WHERE codigo IN ('RC','PEP','SC','CD') AND activo = true
                """));
        Long maximo = jdbc.queryForObject("SELECT MAX(id) FROM tipoidentificacion", Long.class);
        assertEquals(maximo, jdbc.queryForObject("SELECT last_value FROM tipoidentificacion_id_seq", Long.class));
        long siguiente = maximo + 100;
        jdbc.queryForObject("SELECT setval(pg_get_serial_sequence('tipoidentificacion', 'id'), ?, true)",
                Long.class, siguiente);
        jdbc.execute(migracion);
        assertEquals(siguiente, jdbc.queryForObject("SELECT last_value FROM tipoidentificacion_id_seq", Long.class));
    }

    private int permisos(String path, String metodo, String rol) {
        return jdbc.queryForObject("""
                SELECT COUNT(*) FROM endpointrole er
                JOIN endpoint e ON e.id = er.idendpoint
                JOIN rol r ON r.id = er.idrol
                WHERE e.path = ? AND e.http_method = ? AND r.codigo = ?
                """, Integer.class, path, metodo, rol);
    }

    private int contar(String sql) {
        return jdbc.queryForObject(sql, Integer.class);
    }
}
