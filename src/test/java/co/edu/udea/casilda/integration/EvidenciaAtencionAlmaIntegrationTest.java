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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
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
    void validaTiposTamanosCantidadPermisosYEstado() throws Exception {
        String admin = bearer("admin@udea.edu.co");
        String id = crear(admin);
        MockMultipartFile pdf = pdf(10 * 1024 * 1024);
        MockMultipartFile grande = pdf(10 * 1024 * 1024 + 1);
        MockMultipartFile falso = new MockMultipartFile("evidencias", "falso.pdf", "application/pdf", "no pdf".getBytes());
        MockMultipartFile gif = new MockMultipartFile("evidencias", "imagen.gif", "image/gif", new byte[]{'G', 'I', 'F'});
        MockMultipartFile png = new MockMultipartFile("evidencias", "imagen.png", "image/png",
                new byte[]{(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 1, 2});
        MockMultipartFile jpg = new MockMultipartFile("evidencias", "foto.jpg", "image/jpeg",
                new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, 1, 2});

        subir(id, admin, grande).andExpect(status().isPayloadTooLarge())
                .andExpect(jsonPath("$.codigo").value("EVIDENCIA_DEMASIADO_GRANDE"))
                .andExpect(jsonPath("$.detalles.maximoBytes").value(10 * 1024 * 1024))
                .andExpect(jsonPath("$.detalles.nombre").value("evidencia.pdf"));
        subir(id, admin, falso).andExpect(status().isUnsupportedMediaType())
                .andExpect(jsonPath("$.codigo").value("EVIDENCIA_TIPO_NO_PERMITIDO"))
                .andExpect(jsonPath("$.detalles.permitidos", hasSize(3)))
                .andExpect(jsonPath("$.detalles.nombre").value("falso.pdf"));
        subir(id, admin, gif).andExpect(status().isUnsupportedMediaType())
                .andExpect(jsonPath("$.codigo").value("EVIDENCIA_TIPO_NO_PERMITIDO"));
        mockMvc.perform(multipart("/alma/atenciones-aph/{id}/evidencias", id).header("Authorization", admin))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("VALIDACION"))
                .andExpect(jsonPath("$.detalles.evidencias").exists());

        // Dos archivos en la misma petición: se guardan los dos.
        String evidencia = objectMapper.readTree(mockMvc.perform(
                        multipart("/alma/atenciones-aph/{id}/evidencias", id).file(pdf).file(pdf)
                                .header("Authorization", admin))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.version").value(2))
                .andExpect(jsonPath("$.evidencias", hasSize(2)))
                .andExpect(jsonPath("$.evidencias[0].tamanoBytes").value(10 * 1024 * 1024))
                .andReturn().getResponse().getContentAsString()).path("evidencias").get(0).path("idEvidencia").asText();
        assertEquals(2, jdbc.queryForObject("""
                SELECT count(*) FROM evidenciaatencionalma e
                JOIN atencionalmaaph a ON a.id=e.idatencion
                WHERE a.codigo=? AND e.created_by='admin@udea.edu.co' AND e.created_at IS NOT NULL
                  AND a.created_by='admin@udea.edu.co' AND a.created_at IS NOT NULL
                """, Integer.class, id));

        // 20 MB guardados más 10 MB superan el total de 25 MB. No se guarda nada.
        subir(id, admin, pdf).andExpect(status().isPayloadTooLarge())
                .andExpect(jsonPath("$.codigo").value("EVIDENCIAS_TOTAL_EXCEDIDO"))
                .andExpect(jsonPath("$.detalles.maximoBytes").value(25 * 1024 * 1024));
        mockMvc.perform(multipart("/alma/atenciones-aph/{id}/evidencias", id).file(png).file(jpg)
                        .header("Authorization", admin))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.version").value(3))
                .andExpect(jsonPath("$.evidencias", hasSize(4)))
                .andExpect(jsonPath("$.evidencias[2].tipo").value("image/png"))
                .andExpect(jsonPath("$.evidencias[3].tipo").value("image/jpeg"));

        // Cuatro guardados más dos pasan de cinco: se rechaza la petición completa.
        mockMvc.perform(multipart("/alma/atenciones-aph/{id}/evidencias", id).file(pdf(20)).file(pdf(20))
                        .header("Authorization", admin))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.codigo").value("EVIDENCIAS_MAXIMO"))
                .andExpect(jsonPath("$.detalles.maximo").value(5));
        subir(id, admin, pdf(20)).andExpect(status().isCreated()).andExpect(jsonPath("$.evidencias", hasSize(5)));
        subir(id, admin, pdf(20)).andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.codigo").value("EVIDENCIAS_MAXIMO"));

        assertEquals(5, jdbc.queryForObject("""
                SELECT count(*) FROM evidenciaatencionalma e
                JOIN atencionalmaaph a ON a.id=e.idatencion WHERE a.codigo=?
                """, Integer.class, id));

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
    void rechazaLaPeticionCompletaSiUnArchivoNoEsValido() throws Exception {
        // Sin transacción de prueba: el servicio confirma o revierte por su cuenta, como en producción.
        String admin = bearer("admin@udea.edu.co");
        String id = crear(admin);
        try {
            long archivosAntes = archivosEnDisco();
            // El primer archivo es válido y alcanza a copiarse; el segundo falla y revierte todo.
            MockMultipartFile falso = new MockMultipartFile("evidencias", "falso.pdf", "application/pdf",
                    "no pdf".getBytes());
            mockMvc.perform(multipart("/alma/atenciones-aph/{id}/evidencias", id).file(pdf(20)).file(falso)
                            .header("Authorization", admin))
                    .andExpect(status().isUnsupportedMediaType())
                    .andExpect(jsonPath("$.codigo").value("EVIDENCIA_TIPO_NO_PERMITIDO"))
                    .andExpect(jsonPath("$.detalles.nombre").value("falso.pdf"));
            mockMvc.perform(get("/alma/atenciones-aph/{id}", id).header("Authorization", admin))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.version").value(1))
                    .andExpect(jsonPath("$.evidencias", hasSize(0)));
            assertEquals(0, jdbc.queryForObject("""
                    SELECT count(*) FROM evidenciaatencionalma e
                    JOIN atencionalmaaph a ON a.id=e.idatencion WHERE a.codigo=?
                    """, Integer.class, id));
            assertEquals(1, jdbc.queryForObject("""
                    SELECT count(*) FROM eventoatencionalma e
                    JOIN atencionalmaaph a ON a.id=e.idatencion WHERE a.codigo=?
                    """, Integer.class, id));
            // El archivo válido que alcanzó a copiarse también se borra del disco.
            assertEquals(archivosAntes, archivosEnDisco());
        } finally {
            jdbc.update("""
                    DELETE FROM evidenciaatencionalma
                    WHERE idatencion=(SELECT id FROM atencionalmaaph WHERE codigo=?)
                    """, id);
            jdbc.update("DELETE FROM eventoatencionalma WHERE idatencion=(SELECT id FROM atencionalmaaph WHERE codigo=?)", id);
            jdbc.update("DELETE FROM atencionalmaaph WHERE codigo=?", id);
        }
    }

    private long archivosEnDisco() throws Exception {
        Path directorio = Path.of("target/test-uploads/evidencias-alma");
        if (!Files.isDirectory(directorio)) {
            return 0;
        }
        try (var archivos = Files.list(directorio)) {
            return archivos.count();
        }
    }

    @Test
    @Transactional
    void scriptQuitaLaUnicidadPorAtencionYEsIdempotente() throws Exception {
        jdbc.execute("ALTER TABLE evidenciaatencionalma ADD CONSTRAINT uk_evidencia_prueba UNIQUE (idatencion)");
        String script = Files.readString(Path.of("database/update_evidencias_multiples_alma.sql"));
        jdbc.execute(script);
        jdbc.execute(script);
        String unicas = """
                SELECT count(*) FROM pg_constraint con
                JOIN pg_attribute att ON att.attrelid = con.conrelid AND att.attnum = ANY (con.conkey)
                WHERE con.conrelid = to_regclass('evidenciaatencionalma') AND con.contype = 'u' AND att.attname = ?
                """;
        assertEquals(0, jdbc.queryForObject(unicas, Integer.class, "idatencion"));
        // El nombre con que se guarda el archivo sigue siendo único.
        assertEquals(1, jdbc.queryForObject(unicas, Integer.class, "nombrealmacenado"));
        assertEquals(1, jdbc.queryForObject("""
                SELECT count(*) FROM pg_indexes
                WHERE tablename = 'evidenciaatencionalma' AND indexname = 'idx_evidenciaatencionalma_atencion'
                """, Integer.class));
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
    void dosSubidasConcurrentesGuardanLosDosArchivos() throws Exception {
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
            assertEquals(List.of(201, 201), List.of(tareas.get(0).get(20, TimeUnit.SECONDS),
                    tareas.get(1).get(20, TimeUnit.SECONDS)).stream().sorted().toList());
            assertEquals(2, jdbc.queryForObject("""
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
