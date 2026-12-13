package co.edu.udea.casilda.integration;

import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.FileSystemResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.transaction.TestTransaction;
import org.springframework.transaction.annotation.Transactional;

import javax.sql.DataSource;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.hamcrest.Matchers.hasSize;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@TestPropertySource(properties = "app.reportes.evidencias.directorio=target/test-uploads/evidencias-alma")
class EvidenciaAtencionAlmaIntegrationTest extends IntegrationTestBase {
    @Autowired private JdbcTemplate jdbc;
    @Autowired private DataSource dataSource;
    @Autowired private EntityManager entityManager;

    @BeforeEach
    void preparar() {
        jdbc.execute("SELECT setval(pg_get_serial_sequence('endpoint','id'), (SELECT MAX(id) FROM endpoint))");
        new ResourceDatabasePopulator(
                new FileSystemResource("database/update_add_rol_tecnico_aph.sql"),
                new FileSystemResource("database/update_permisos_borrador_alma_aph.sql"),
                new FileSystemResource("database/update_evidencias_atencion_alma.sql")).execute(dataSource);
    }

    @Test
    @Transactional
    void validaPdfUnicoTamanoPermisosYEstado() throws Exception {
        String admin = bearer("admin@udea.edu.co");
        String id = crear(admin);
        MockMultipartFile pdf = pdf(10 * 1024 * 1024);
        MockMultipartFile grande = pdf(10 * 1024 * 1024 + 1);
        MockMultipartFile falso = new MockMultipartFile("evidencias", "falso.pdf", "application/pdf", "no pdf".getBytes());
        MockMultipartFile png = new MockMultipartFile("evidencias", "imagen.png", "image/png", new byte[]{1, 2});

        subir(id, admin, grande).andExpect(status().isPayloadTooLarge())
                .andExpect(jsonPath("$.codigo").value("EVIDENCIA_DEMASIADO_GRANDE"));
        subir(id, admin, falso).andExpect(status().isBadRequest());
        subir(id, admin, png).andExpect(status().isBadRequest());
        mockMvc.perform(multipart("/alma/atenciones-aph/{id}/evidencias", id).file(pdf).file(pdf)
                        .header("Authorization", admin))
                .andExpect(status().isBadRequest());
        String evidencia = objectMapper.readTree(subir(id, admin, pdf).andExpect(status().isCreated())
                .andExpect(jsonPath("$.version").value(2))
                .andExpect(jsonPath("$.evidencias", hasSize(1)))
                .andExpect(jsonPath("$.evidencias[0].tamanoBytes").value(10 * 1024 * 1024))
                .andReturn().getResponse().getContentAsString()).path("evidencias").get(0).path("idEvidencia").asText();
        assertEquals(1, jdbc.queryForObject("""
                SELECT count(*) FROM evidenciaatencionalma e
                JOIN atencionalmaaph a ON a.id=e.idatencion
                WHERE a.codigo=? AND e.created_by='admin@udea.edu.co' AND e.created_at IS NOT NULL
                  AND a.created_by='admin@udea.edu.co' AND a.created_at IS NOT NULL
                """, Integer.class, id));
        subir(id, admin, pdf).andExpect(status().isBadRequest());
        mockMvc.perform(delete("/alma/atenciones-aph/{id}/evidencias/{evi}", id, evidencia)
                        .header("Authorization", bearer("profesional@udea.edu.co")))
                .andExpect(status().isForbidden());
        jdbc.update("UPDATE atencionalmaaph SET estado='CERRADO' WHERE codigo=?", id);
        entityManager.clear();
        mockMvc.perform(delete("/alma/atenciones-aph/{id}/evidencias/{evi}", id, evidencia)
                        .header("Authorization", admin))
                .andExpect(status().isUnprocessableEntity()).andExpect(jsonPath("$.codigo").value("ATENCION_NO_EDITABLE"));
    }

    @Test
    @Transactional
    void eliminaArchivoSiLaTransaccionRevierte() throws Exception {
        String admin = bearer("admin@udea.edu.co");
        String id = crear(admin);
        subir(id, admin, pdf(20)).andExpect(status().isCreated());
        String nombre = jdbc.queryForObject("SELECT nombrealmacenado FROM evidenciaatencionalma", String.class);
        Path ruta = Path.of("target/test-uploads/evidencias-alma", nombre);
        assertTrue(Files.exists(ruta));
        TestTransaction.flagForRollback();
        TestTransaction.end();
        assertFalse(Files.exists(ruta));
    }

    @Test
    @Transactional
    void eliminaArchivoSoloDespuesDeConfirmarElBorrado() throws Exception {
        String admin = bearer("admin@udea.edu.co");
        String id = crear(admin);
        String evi = objectMapper.readTree(subir(id, admin, pdf(20)).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString()).path("evidencias").get(0).path("idEvidencia").asText();
        String nombre = jdbc.queryForObject("SELECT nombrealmacenado FROM evidenciaatencionalma WHERE idatencion="
                + "(SELECT id FROM atencionalmaaph WHERE codigo=?)", String.class, id);
        Path ruta = Path.of("target/test-uploads/evidencias-alma", nombre);
        TestTransaction.flagForCommit();
        TestTransaction.end();
        TestTransaction.start();
        mockMvc.perform(delete("/alma/atenciones-aph/{id}/evidencias/{evi}", id, evi)
                        .header("Authorization", admin))
                .andExpect(status().isOk()).andExpect(jsonPath("$.evidencias", hasSize(0)));
        assertTrue(Files.exists(ruta));
        TestTransaction.flagForRollback();
        TestTransaction.end();
        assertTrue(Files.exists(ruta));
        TestTransaction.start();
        mockMvc.perform(delete("/alma/atenciones-aph/{id}/evidencias/{evi}", id, evi)
                        .header("Authorization", admin))
                .andExpect(status().isOk());
        TestTransaction.flagForCommit();
        TestTransaction.end();
        assertFalse(Files.exists(ruta));
    }

    @Test
    void admiteSoloUnArchivoCuandoDosSubidasConcurren() throws Exception {
        String admin = bearer("admin@udea.edu.co");
        String id = crear(admin);
        var executor = Executors.newFixedThreadPool(2);
        try {
            CountDownLatch listos = new CountDownLatch(2);
            CountDownLatch inicio = new CountDownLatch(1);
            var tareas = List.of(1, 2).stream().map(numero -> executor.submit(() -> {
                listos.countDown();
                if (!inicio.await(10, TimeUnit.SECONDS)) {
                    throw new IllegalStateException("No se pudo iniciar la prueba concurrente");
                }
                return subir(id, admin, pdf(20)).andReturn().getResponse().getStatus();
            })).toList();
            assertTrue(listos.await(10, TimeUnit.SECONDS));
            inicio.countDown();
            assertEquals(List.of(201, 400), List.of(tareas.get(0).get(20, TimeUnit.SECONDS),
                    tareas.get(1).get(20, TimeUnit.SECONDS)).stream().sorted().toList());
            assertEquals(1, jdbc.queryForObject("""
                    SELECT count(*) FROM evidenciaatencionalma e
                    JOIN atencionalmaaph a ON a.id=e.idatencion WHERE a.codigo=?
                    """, Integer.class, id));
        } finally {
            executor.shutdownNow();
            executor.awaitTermination(20, TimeUnit.SECONDS);
            List<Long> evidencias = jdbc.queryForList("""
                    SELECT e.id FROM evidenciaatencionalma e
                    JOIN atencionalmaaph a ON a.id=e.idatencion WHERE a.codigo=?
                    """, Long.class, id);
            for (Long evidencia : evidencias) {
                mockMvc.perform(delete("/alma/atenciones-aph/{id}/evidencias/{evi}",
                                id, "EVI-%04d".formatted(evidencia)).header("Authorization", admin))
                        .andExpect(status().isOk());
            }
            jdbc.update("DELETE FROM eventoatencionalma WHERE idatencion=(SELECT id FROM atencionalmaaph WHERE codigo=?)", id);
            jdbc.update("DELETE FROM atencionalmaaph WHERE codigo=?", id);
        }
    }

    private String crear(String auth) throws Exception {
        return objectMapper.readTree(mockMvc.perform(post("/alma/atenciones-aph")
                        .header("Authorization", auth).contentType(APPLICATION_JSON).content("""
                                {"canalIngreso":"LLAMADA",
                                 "persona":{"tipoIdentificacion":"CC","numeroIdentificacion":"1000000001"}}
                                """))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()).path("idAtencion").asText();
    }

    private org.springframework.test.web.servlet.ResultActions subir(String id, String auth, MockMultipartFile archivo)
            throws Exception {
        return mockMvc.perform(multipart("/alma/atenciones-aph/{id}/evidencias", id).file(archivo)
                .header("Authorization", auth));
    }

    private MockMultipartFile pdf(int size) {
        byte[] bytes = new byte[size];
        System.arraycopy("%PDF-".getBytes(), 0, bytes, 0, 5);
        return new MockMultipartFile("evidencias", "evidencia.pdf", "application/pdf", bytes);
    }
}
