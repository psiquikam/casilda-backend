package co.edu.udea.casilda.integration;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;
import org.testcontainers.containers.PostgreSQLContainer;

import javax.sql.DataSource;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Corre, en orden y dos veces, la lista de scripts de docs/DESPLIEGUE_BD_LINEA_ALMA.md sobre el esquema
 * que crea Hibernate. Si se agrega o reordena un script, hay que cambiarlo aquí y en ese documento.
 * No incluye hotfix_catalogos_linea_alma.sql, que tiene su propia prueba sobre una copia del esquema
 * (CatalogosAlmaHotfixEsquemaRealIntegrationTest).
 */
@SpringBootTest
@ActiveProfiles("test")
@Sql(scripts = "/sql/integration-seed.sql")
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class SecuenciaDespliegueLineaAlmaIntegrationTest {

    /** Mismo orden que la lista numerada del documento de despliegue. */
    static final List<String> SECUENCIA = List.of(
            "initial_data.sql",
            "update_tipos_identificacion.sql",
            "migration_alma_aph.sql",
            "migration_primer_contacto_psicologia.sql",
            "update_seguimientos_remisiones_alma.sql",
            "update_cierre_observaciones_remisiones_alma.sql",
            "update_remisiones_psicologia_casos_alma.sql",
            "update_evidencias_atencion_alma.sql",
            "update_evidencias_multiples_alma.sql",
            "insert_catalogos_aph.sql",
            "update_rutas_linea_123_alma.sql",
            "update_contrato_front_linea_alma.sql",
            "insert_catalogos_primer_contacto_psicologia.sql",
            "update_roles_catalogo_linea_alma.sql",
            "update_ciclo_caso_psicologia.sql",
            "update_fase3_formulario_violeta.sql",
            "update_permisos_derivaciones_recibidas_ea.sql");

    // Contenedor propio, arrancado a mano como en IntegrationTestBase. No lo maneja @Testcontainers:
    // así sigue vivo cuando @DirtiesContext cierra el contexto y Hibernate borra el esquema.
    // Lo retira Testcontainers al terminar la JVM de pruebas.
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine")
            .withDatabaseName("casilda")
            .withUsername("test")
            .withPassword("test");

    static {
        POSTGRES.start();
    }

    @DynamicPropertySource
    static void registerDataSourceProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
    }

    @Autowired private DataSource dataSource;
    @Autowired private JdbcTemplate jdbc;
    @Autowired @Qualifier("requestMappingHandlerMapping") private RequestMappingHandlerMapping rutas;

    @Test
    void laSecuenciaDejaOperativasLasRutasDeLineaAlmaYSePuedeRepetir() throws Exception {
        jdbc.queryForObject("""
                SELECT setval(pg_get_serial_sequence('endpoint', 'id'),
                              (SELECT MAX(id) FROM endpoint), true)
                """, Long.class);

        List<String> permisosPrimeraVuelta = null;
        for (int vuelta = 0; vuelta < 2; vuelta++) {
            for (String script : SECUENCIA) {
                ejecutar(script);
            }
            List<String> permisos = jdbc.queryForList("""
                    SELECT e.path || ' ' || e.http_method || ' ' || r.codigo FROM endpointrole er
                    JOIN endpoint e ON e.id = er.idendpoint JOIN rol r ON r.id = er.idrol
                    WHERE e.path LIKE '/alma/%' ORDER BY 1
                    """, String.class);
            if (vuelta == 0) {
                permisosPrimeraVuelta = permisos;
            } else {
                assertEquals(permisosPrimeraVuelta, permisos);
            }
        }

        for (String rol : List.of("ALMA_APH", "ALMA_PSICOLOGIA", "ALMA_COORDINACION", "EA_COORDINACION")) {
            assertEquals(1, jdbc.queryForObject(
                    "SELECT count(*) FROM rol WHERE codigo = ? AND activo", Integer.class, rol), rol);
        }
        assertEquals(0, jdbc.queryForObject("SELECT count(*) FROM rol WHERE codigo = 'TECNICO_APH'", Integer.class));

        // Cada ruta /alma/* que publica la aplicación tiene su fila de permisos, con ADMIN incluido.
        List<String> sinPermiso = new ArrayList<>();
        int revisadas = 0;
        for (var registro : rutas.getHandlerMethods().entrySet()) {
            for (String patron : registro.getKey().getPatternValues()) {
                if (!patron.startsWith("/alma/") || patron.startsWith("/alma/catalogos")) {
                    continue;
                }
                for (RequestMethod metodo : registro.getKey().getMethodsCondition().getMethods()) {
                    revisadas++;
                    Integer filas = jdbc.queryForObject("""
                            SELECT count(*) FROM endpoint e
                            JOIN endpointrole er ON er.idendpoint = e.id
                            JOIN rol r ON r.id = er.idrol AND r.codigo = 'ADMIN'
                            WHERE e.activo AND NOT e.publico AND e.http_method = ?
                              AND regexp_replace(e.path, '\\{[^}]*\\}', '{}', 'g')
                                  = regexp_replace(?, '\\{[^}]*\\}', '{}', 'g')
                            """, Integer.class, metodo.name(), patron);
                    if (filas == null || filas == 0) {
                        sinPermiso.add(metodo.name() + " " + patron);
                    }
                }
            }
        }
        assertTrue(revisadas >= 38, "Rutas /alma revisadas: " + revisadas);
        assertTrue(sinPermiso.isEmpty(), "Rutas sin permiso para ADMIN: " + sinPermiso);

        // PROFESIONAL y COORDINADOR solo conservan la remisión a APH desde sus módulos.
        assertEquals(0, jdbc.queryForObject("""
                SELECT count(*) FROM endpointrole er
                JOIN endpoint e ON e.id = er.idendpoint JOIN rol r ON r.id = er.idrol
                WHERE e.path LIKE '/alma/%' AND e.path <> '/alma/remisiones-aph'
                  AND r.codigo IN ('PROFESIONAL', 'COORDINADOR')
                """, Integer.class));

        for (String catalogo : List.of("estratos", "rutas-externas", "destinos-internos",
                "motivos-cierre-aph", "motivos-cierre-psicologia")) {
            assertFalse(jdbc.queryForList(
                    "SELECT codigo FROM catalogoalmaitem WHERE catalogo = ? AND activo", String.class, catalogo)
                    .isEmpty(), catalogo);
        }
        // Ya no hay unicidad por atención; la del nombre almacenado se conserva.
        String unicas = """
                SELECT count(*) FROM pg_constraint con
                JOIN pg_attribute att ON att.attrelid = con.conrelid AND att.attnum = ANY (con.conkey)
                WHERE con.conrelid = to_regclass('evidenciaatencionalma') AND con.contype = 'u' AND att.attname = ?
                """;
        assertEquals(0, jdbc.queryForObject(unicas, Integer.class, "idatencion"));
        assertEquals(1, jdbc.queryForObject(unicas, Integer.class, "nombrealmacenado"));
        assertEquals(1, jdbc.queryForObject("""
                SELECT count(*) FROM information_schema.columns
                WHERE table_schema = current_schema() AND table_name = 'casopsicologia'
                  AND column_name = 'motivocierre'
                """, Integer.class));
    }

    @Test
    void lasMigracionesNoReutilizanValoresReservadosDeEndpoints() throws Exception {
        for (String script : List.of("update_roles_catalogo_linea_alma.sql",
                "update_ciclo_caso_psicologia.sql", "update_fase3_formulario_violeta.sql")) {
            for (boolean utilizada : List.of(true, false)) {
                long reservado = jdbc.queryForObject("""
                        SELECT setval(pg_get_serial_sequence('endpoint', 'id'),
                                      (SELECT MAX(id) + 10000 FROM endpoint), ?)
                        """, Long.class, utilizada);
                ejecutar(script);
                long siguiente = jdbc.queryForObject(
                        "SELECT nextval(pg_get_serial_sequence('endpoint', 'id'))", Long.class);
                assertTrue(siguiente > reservado, script + ": reutilizó un valor reservado");
            }
        }
    }

    @Test
    void lasMigracionesAdelantanUnaSecuenciaAtrasadaONoUtilizada() throws Exception {
        for (String script : List.of("update_roles_catalogo_linea_alma.sql",
                "update_ciclo_caso_psicologia.sql", "update_fase3_formulario_violeta.sql")) {
            for (boolean igualAlMaximo : List.of(false, true)) {
                long maximo = jdbc.queryForObject("SELECT MAX(id) FROM endpoint", Long.class);
                jdbc.queryForObject("""
                        SELECT setval(pg_get_serial_sequence('endpoint', 'id'), ?, false)
                        """, Long.class, igualAlMaximo ? maximo : 1L);
                ejecutar(script);
                long siguiente = jdbc.queryForObject(
                        "SELECT nextval(pg_get_serial_sequence('endpoint', 'id'))", Long.class);
                assertTrue(siguiente > maximo, script + ": secuencia no sincronizada");
            }
        }
    }

    private void ejecutar(String script) throws Exception {
        String sql = Files.readString(Path.of("database", script)).replace("\r\n", "\n");
        try (Connection conexion = dataSource.getConnection(); Statement sentencia = conexion.createStatement()) {
            conexion.setAutoCommit(true);
            sentencia.execute(sql);
        } catch (java.sql.SQLException ex) {
            throw new AssertionError("Falló " + script + ": " + ex.getMessage(), ex);
        }
    }
}
