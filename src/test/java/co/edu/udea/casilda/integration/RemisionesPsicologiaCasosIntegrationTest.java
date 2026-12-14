package co.edu.udea.casilda.integration;

import co.edu.udea.casilda.repository.CasoPsicologiaRepository;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.FileSystemResource;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.test.context.transaction.TestTransaction;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import javax.sql.DataSource;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.hamcrest.Matchers.hasSize;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class RemisionesPsicologiaCasosIntegrationTest extends IntegrationTestBase {
    @Autowired private JdbcTemplate jdbc;
    @Autowired private DataSource dataSource;
    @Autowired private EntityManager entityManager;
    @Autowired private CasoPsicologiaRepository casosPsicologia;
    @Autowired private PlatformTransactionManager transactionManager;

    @BeforeEach
    void preparar() throws Exception {
        jdbc.execute("SELECT setval(pg_get_serial_sequence('endpoint','id'), (SELECT MAX(id) FROM endpoint))");
        var scripts = new ResourceDatabasePopulator(
                new FileSystemResource("database/update_add_rol_tecnico_aph.sql"),
                new FileSystemResource("database/update_permisos_borrador_alma_aph.sql"),
                new FileSystemResource("database/insert_catalogos_aph.sql"),
                new FileSystemResource("database/migration_primer_contacto_psicologia.sql"));
        scripts.execute(dataSource);
        scripts.execute(dataSource);
        for (String nombre : new String[]{"update_seguimientos_remisiones_alma.sql",
                "update_remisiones_psicologia_casos_alma.sql"}) {
            String sql = Files.readString(Path.of("database", nombre))
                    .replace("\nBEGIN;\n", "\n").replace("\nCOMMIT;", "\n");
            jdbc.execute(sql);
            jdbc.execute(sql);
        }
        aplicarRolesLineaAlma(dataSource);
    }

    @Test
    @Transactional
    void profesionalGestionaRemisionesDeNovedadSinSerElTomador() throws Exception {
        jdbc.update("""
                INSERT INTO atencionalmaaph (codigo,version,estado,fechaderivacion,idusuariotomadorpsicologia,
                    datos,fecha_creacion,fecha_actualizacion)
                VALUES ('ALMA-2091-000001',1,'PENDIENTE_PSICOLOGIA',now(),1,
                    '{"canalIngreso":"LLAMADA","persona":{"tipoIdentificacion":"CC","numeroIdentificacion":"1000000001"}}'::jsonb,
                    now(),now())
                """);
        String profesional = bearer("profesional@udea.edu.co");
        String derivacion = crearInterna(profesional, "ATENCION_APH", "ALMA-2091-000001");
        mockMvc.perform(get("/alma/derivaciones/internas").header("Authorization", profesional)
                        .param("tipoContexto", "ATENCION_APH").param("idContexto", "ALMA-2091-000001"))
                .andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(1)));
        seguimientoInterna(profesional, derivacion);
        jdbc.update("UPDATE atencionalmaaph SET estado='CERRADO' WHERE codigo='ALMA-2091-000001'");
        entityManager.clear();
        mockMvc.perform(post("/alma/derivaciones/internas/{id}/seguimientos", derivacion)
                        .header("Authorization", profesional).contentType(APPLICATION_JSON).content(novedad()))
                .andExpect(status().isUnprocessableEntity());
        jdbc.update("UPDATE atencionalmaaph SET fechaderivacion=NULL,estado='BORRADOR' WHERE codigo='ALMA-2091-000001'");
        entityManager.clear();
        // Sin derivación a Psicología, quien tiene ALMA_PSICOLOGIA lee las remisiones pero no las gestiona.
        mockMvc.perform(get("/alma/derivaciones/internas").header("Authorization", profesional)
                        .param("tipoContexto", "ATENCION_APH").param("idContexto", "ALMA-2091-000001"))
                .andExpect(status().isOk());
        mockMvc.perform(post("/alma/derivaciones/internas").header("Authorization", profesional)
                        .contentType(APPLICATION_JSON).content("""
                                {"tipoContexto":"ATENCION_APH","idContexto":"ALMA-2091-000001","destino":"SPYB",
                                 "motivo":"Motivo ficticio","peligroInminente":true}
                                """))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.codigo").value("SIN_PERMISO"));
    }

    @Test
    @Transactional
    void operaSobreCasosPropiosYLegadosInclusoCerrados() throws Exception {
        jdbc.update("""
                INSERT INTO casopsicologia (codigo,version,estado,prioridad,idtipoidentificacion,
                    numerodocumento,idprofesional,fechaapertura,fechaactualizacion)
                SELECT 'CAS-2091-000001',1,'CERRADO','MEDIA',id,'1000000001',1,now(),now()
                FROM tipoidentificacion WHERE codigo='CC'
                """);
        jdbc.update("INSERT INTO estadocaso (id,nombre) VALUES (9862,'Cerrado')");
        jdbc.update("INSERT INTO estadocita (id,nombre) VALUES (9862,'Prueba')");
        jdbc.update("INSERT INTO regimen (id,nombre) VALUES (9862,'Prueba')");
        jdbc.update("INSERT INTO eps (id,nombre) VALUES (9862,'Prueba')");
        jdbc.update("INSERT INTO cita (id,idsolicitudatencion,fecha,idestadocita) VALUES (9862,100,now(),9862)");
        jdbc.update("""
                INSERT INTO caso (id,codigo,idcita,ididentidadgenero,idregimen,ideps,idestadocaso)
                VALUES (9862,'CAS-LEGACY-TEST',9862,1,9862,9862,9862)
                """);
        String profesional = bearer("profesional@udea.edu.co");
        for (String caso : new String[]{"CAS-2091-000001", "CAS-LEGACY-TEST"}) {
            String derivacion = crearInterna(profesional, "CASO", caso);
            seguimientoInterna(profesional, derivacion);
            mockMvc.perform(patch("/alma/derivaciones/internas/{id}", derivacion)
                            .header("Authorization", profesional).contentType(APPLICATION_JSON)
                            .content("{\"version\":2,\"estado\":\"CERRADA\",\"resultado\":\"Gestionada\"}"))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.tipoContexto").value("CASO"))
                    .andExpect(jsonPath("$.idContexto").value(caso));
            String ruta = objectMapper.readTree(mockMvc.perform(post("/alma/rutas-externas")
                            .header("Authorization", profesional).contentType(APPLICATION_JSON)
                            .content("""
                                    {"tipoContexto":"CASO","idContexto":"%s","entidad":"FISCALIA",
                                     "motivo":"Motivo ficticio","fechaActivacion":"2026-01-01",
                                     "consentimiento":{"otorgado":true,"medio":"VERBAL","fechaRegistro":"2026-01-01T10:00:00Z"}}
                                    """.formatted(caso)))
                    .andExpect(status().isCreated()).andExpect(jsonPath("$.tipoContexto").value("CASO"))
                    .andExpect(jsonPath("$.idContexto").value(caso))
                    .andReturn().getResponse().getContentAsString()).path("idRuta").asText();
            mockMvc.perform(post("/alma/rutas-externas/{id}/seguimientos", ruta)
                            .header("Authorization", profesional).contentType(APPLICATION_JSON).content(novedad()))
                    .andExpect(status().isCreated()).andExpect(jsonPath("$.version").value(2));
            mockMvc.perform(patch("/alma/rutas-externas/{id}", ruta)
                            .header("Authorization", profesional).contentType(APPLICATION_JSON)
                            .content("{\"version\":2,\"estado\":\"CERRADA\",\"resultado\":\"ATENDIDA\"}"))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.idContexto").value(caso));
            mockMvc.perform(get("/alma/rutas-externas").header("Authorization", profesional)
                            .param("tipoContexto", "CASO").param("idContexto", caso))
                    .andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(1)));
        }
        assertEquals(6, jdbc.queryForObject("SELECT count(*) FROM eventocasopsicologia", Integer.class));
        assertEquals(6, jdbc.queryForObject("""
                SELECT count(*) FROM eventocasopsicologia e
                JOIN casopsicologia c ON c.id=e.idcasopsicologia
                JOIN usuario u ON u.id=e.idusuario
                WHERE c.codigo='CAS-2091-000001' AND u.id=3
                  AND e.detalle='Se registró una acción sobre las remisiones del caso.'
                """, Integer.class));
        assertEquals(6, jdbc.queryForObject("""
                SELECT count(*) FROM eventocasopsicologia
                WHERE created_by='profesional@udea.edu.co' AND created_at IS NOT NULL
                """, Integer.class));
        assertEquals(1, jdbc.queryForObject("""
                SELECT count(*) FROM rutaexternaalma
                WHERE codigocasopsicologia='CAS-2091-000001'
                  AND created_by='profesional@udea.edu.co' AND created_at IS NOT NULL
                """, Integer.class));
        // REVISOR lee las remisiones del caso, pero no las modifica.
        mockMvc.perform(get("/alma/rutas-externas").header("Authorization", bearer("revisor@udea.edu.co"))
                        .param("tipoContexto", "CASO").param("idContexto", "CAS-2091-000001"))
                .andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(1)));
        mockMvc.perform(post("/alma/rutas-externas").header("Authorization", bearer("revisor@udea.edu.co"))
                        .contentType(APPLICATION_JSON).content("{}"))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.codigo").value("SIN_PERMISO"));
        mockMvc.perform(get("/alma/rutas-externas").header("Authorization", profesional)
                        .param("tipoContexto", "CASO").param("idContexto", "CAS-INEXISTENTE"))
                .andExpect(status().isNotFound());
    }

    @Test
    void bloqueaElCasoPropioMientrasSeGestionaUnaRemision() throws Exception {
        jdbc.update("""
                INSERT INTO casopsicologia (codigo,version,estado,prioridad,idtipoidentificacion,
                    numerodocumento,idprofesional,fechaapertura,fechaactualizacion)
                VALUES ('CAS-2091-000002',1,'ABIERTO','MEDIA',1,'1000000001',1,now(),now())
                """);
        var executor = Executors.newSingleThreadExecutor();
        var bloqueado = new CountDownLatch(1);
        var liberar = new CountDownLatch(1);
        var trabajo = executor.submit(() -> new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            assertTrue(casosPsicologia.findWithLockByCodigo("CAS-2091-000002").isPresent());
            bloqueado.countDown();
            try {
                if (!liberar.await(10, TimeUnit.SECONDS)) {
                    throw new IllegalStateException("No se liberó el bloqueo");
                }
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException("Espera del bloqueo interrumpida", ex);
            }
        }));
        try {
            assertTrue(bloqueado.await(10, TimeUnit.SECONDS));
            assertThrows(PessimisticLockingFailureException.class,
                    () -> new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
                        jdbc.execute("SET LOCAL lock_timeout = '500ms'");
                        casosPsicologia.findWithLockByCodigo("CAS-2091-000002");
                    }));
        } finally {
            liberar.countDown();
            try {
                trabajo.get(10, TimeUnit.SECONDS);
            } finally {
                executor.shutdownNow();
                executor.awaitTermination(10, TimeUnit.SECONDS);
                jdbc.update("DELETE FROM casopsicologia WHERE codigo='CAS-2091-000002'");
            }
        }
    }

    @Test
    void cierresConcurrentesNoSobrescribenLaDerivacionDeUnCaso() throws Exception {
        Long idCaso = jdbc.queryForObject("""
                INSERT INTO casopsicologia (codigo,version,estado,prioridad,idtipoidentificacion,
                    numerodocumento,idprofesional,fechaapertura,fechaactualizacion)
                VALUES ('CAS-2091-000004',1,'ABIERTO','MEDIA',1,'1000000001',1,now(),now())
                RETURNING id
                """, Long.class);
        var executor = Executors.newFixedThreadPool(2);
        try {
            String auth = bearer("profesional@udea.edu.co");
            String derivacion = crearInterna(auth, "CASO", "CAS-2091-000004");
            var listos = new CountDownLatch(2);
            var inicio = new CountDownLatch(1);
            var tareas = List.of(1, 2).stream().map(numero -> executor.submit(() -> {
                listos.countDown();
                if (!inicio.await(10, TimeUnit.SECONDS)) {
                    throw new IllegalStateException("No se pudo iniciar la prueba concurrente");
                }
                return mockMvc.perform(patch("/alma/derivaciones/internas/{id}", derivacion)
                                .header("Authorization", auth).contentType(APPLICATION_JSON)
                                .content("{\"version\":1,\"estado\":\"CERRADA\",\"resultado\":\"Gestionada\"}"))
                        .andReturn().getResponse().getStatus();
            })).toList();
            assertTrue(listos.await(10, TimeUnit.SECONDS));
            inicio.countDown();
            assertEquals(List.of(200, 422), List.of(tareas.get(0).get(20, TimeUnit.SECONDS),
                    tareas.get(1).get(20, TimeUnit.SECONDS)).stream().sorted().toList());
            assertEquals(2, jdbc.queryForObject(
                    "SELECT version FROM derivacioninternaalma WHERE idcasopsicologia=?", Integer.class, idCaso));
            assertEquals(2, jdbc.queryForObject(
                    "SELECT count(*) FROM eventocasopsicologia WHERE idcasopsicologia=?", Integer.class, idCaso));
        } finally {
            executor.shutdownNow();
            executor.awaitTermination(20, TimeUnit.SECONDS);
            jdbc.update("DELETE FROM eventocasopsicologia WHERE idcasopsicologia=?", idCaso);
            jdbc.update("DELETE FROM derivacioninternaalma WHERE idcasopsicologia=?", idCaso);
            jdbc.update("DELETE FROM casopsicologia WHERE id=?", idCaso);
        }
    }

    @Test
    @Transactional
    void revierteLaRemisionYElEventoSiLaTransaccionNoSeConfirma() throws Exception {
        Long idCaso = jdbc.queryForObject("""
                INSERT INTO casopsicologia (codigo,version,estado,prioridad,idtipoidentificacion,
                    numerodocumento,idprofesional,fechaapertura,fechaactualizacion)
                VALUES ('CAS-2091-000003',1,'ABIERTO','MEDIA',1,'1000000001',1,now(),now())
                RETURNING id
                """, Long.class);
        crearInterna(bearer("profesional@udea.edu.co"), "CASO", "CAS-2091-000003");
        assertEquals(1, jdbc.queryForObject("""
                SELECT count(*) FROM eventocasopsicologia e
                JOIN casopsicologia c ON c.id=e.idcasopsicologia WHERE c.codigo='CAS-2091-000003'
                """, Integer.class));

        TestTransaction.flagForRollback();
        TestTransaction.end();
        assertEquals(0, jdbc.queryForObject(
                "SELECT count(*) FROM casopsicologia WHERE codigo='CAS-2091-000003'", Integer.class));
        assertEquals(0, jdbc.queryForObject(
                "SELECT count(*) FROM derivacioninternaalma WHERE codigocasopsicologia='CAS-2091-000003'",
                Integer.class));
        assertEquals(0, jdbc.queryForObject(
                "SELECT count(*) FROM eventocasopsicologia WHERE idcasopsicologia=?", Integer.class, idCaso));
    }

    private String crearInterna(String auth, String tipo, String codigo) throws Exception {
        return objectMapper.readTree(mockMvc.perform(post("/alma/derivaciones/internas")
                        .header("Authorization", auth).contentType(APPLICATION_JSON)
                        .content("""
                                {"tipoContexto":"%s","idContexto":"%s","destino":"SPYB",
                                 "motivo":"Motivo ficticio","peligroInminente":true}
                                """.formatted(tipo, codigo)))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.tipoContexto").value(tipo))
                .andExpect(jsonPath("$.idContexto").value(codigo))
                .andReturn().getResponse().getContentAsString()).path("idDerivacion").asText();
    }

    private void seguimientoInterna(String auth, String id) throws Exception {
        mockMvc.perform(post("/alma/derivaciones/internas/{id}/seguimientos", id)
                        .header("Authorization", auth).contentType(APPLICATION_JSON).content(novedad()))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.version").value(2));
    }

    private String novedad() {
        return "{\"fechaHora\":\"2026-01-01T10:00:00Z\",\"novedad\":\"Seguimiento ficticio\"}";
    }
}
