package co.edu.udea.casilda.integration;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.FileSystemResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import javax.sql.DataSource;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@EnabledIfEnvironmentVariable(named = "CASILDA_EVIDENCIAS_DB_TEST_URL", matches = "jdbc:postgresql://127\\.0\\.0\\.1:[0-9]+/casilda_evidencias_test")
class EvidenciaSolicitudPostgresTest extends IntegrationTestSupport {
    @Autowired JdbcTemplate jdbc;
    @Autowired DataSource dataSource;

    @DynamicPropertySource
    static void propiedades(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> System.getenv("CASILDA_EVIDENCIAS_DB_TEST_URL"));
        registry.add("spring.datasource.username", () -> System.getenv("CASILDA_EVIDENCIAS_DB_TEST_USER"));
        registry.add("spring.datasource.password", () -> System.getenv("CASILDA_EVIDENCIAS_DB_TEST_PASSWORD"));
        registry.add("app.reportes.evidencias.directorio", () -> System.getenv("CASILDA_EVIDENCIAS_TEST_DIRECTORY"));
    }

    @Test
    void guardaConsultaDescargaYProtegeEvidenciasEnPostgres() throws Exception {
        jdbc.execute("SELECT setval(pg_get_serial_sequence('endpoint', 'id'), (SELECT MAX(id) FROM endpoint))");
        var permisos = new ResourceDatabasePopulator(
                new FileSystemResource(Path.of("database", "update_permisos_evidencias_solicitud.sql")));
        permisos.execute(dataSource);
        permisos.execute(dataSource);
        String usuario = bearer("user@udea.edu.co");
        String admin = bearer("admin@udea.edu.co");
        var creacion = mockMvc.perform(post("/solicitudes/acompanamiento")
                        .header("Authorization", usuario)
                        .contentType("application/json")
                        .content("""
                                {
                                  "tipoSolicitudId": 1,
                                  "medioSolicitudId": 1,
                                  "descripcionHechos": "Solicitud sintetica para probar evidencias",
                                  "datosSolicitante": {
                                    "primerNombre": "Ana",
                                    "primerApellido": "Gomez",
                                    "tipoDocumentoId": 1,
                                    "numeroDocumento": "100000001",
                                    "identidadGeneroId": 1,
                                    "correos": [{"tipoId": 1, "correo": "ana@example.edu.co"}],
                                    "telefonos": [{"tipoId": 1, "telefono": "3000000000"}]
                                  }
                                }
                                """))
                .andExpect(status().isCreated()).andReturn();
        long solicitudId = objectMapper.readTree(creacion.getResponse().getContentAsString()).get("id").asLong();
        byte[] pdf = "%PDF-1.4 evidencia de prueba".getBytes();
        byte[] imagen = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 1, 2, 3};
        String ruta = "/solicitudes/acompanamiento/" + solicitudId + "/evidencias";
        var subida = mockMvc.perform(multipart(ruta)
                        .file(new MockMultipartFile("archivos", "prueba.pdf", "application/pdf", pdf))
                        .file(new MockMultipartFile("archivos", "imagen.png", "image/png", imagen))
                        .header("Authorization", usuario))
                .andExpect(status().isCreated()).andReturn();
        var adjuntos = objectMapper.readTree(subida.getResponse().getContentAsString());
        long evidenciaId = adjuntos.get(0).get("id").asLong();
        long imagenId = adjuntos.get(1).get("id").asLong();

        assertEquals(2, jdbc.queryForObject("SELECT count(*) FROM evidenciasolicitud WHERE idsolicitud=?", Integer.class, solicitudId));
        mockMvc.perform(get(ruta).header("Authorization", usuario))
                .andExpect(status().isOk()).andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$[0].nombre").value("prueba.pdf"));
        mockMvc.perform(get(ruta + "/{id}/descarga", evidenciaId).header("Authorization", usuario))
                .andExpect(status().isOk()).andExpect(content().bytes(pdf));
        mockMvc.perform(get(ruta + "/{id}/descarga", imagenId).header("Authorization", usuario))
                .andExpect(status().isOk()).andExpect(content().bytes(imagen));
        mockMvc.perform(get("/solicitudes/acompanamiento/100/evidencias/{id}/descarga", evidenciaId).header("Authorization", admin))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/solicitudes/acompanamiento/100/evidencias").header("Authorization", usuario))
                .andExpect(status().isNotFound());
        mockMvc.perform(multipart("/solicitudes/acompanamiento/100/evidencias")
                        .file(new MockMultipartFile("archivos", "prueba.pdf", "application/pdf", pdf))
                        .header("Authorization", usuario))
                .andExpect(status().isNotFound());
        mockMvc.perform(get(ruta))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(multipart(ruta)
                        .file(new MockMultipartFile("archivos", "segundo.pdf", "application/pdf", pdf))
                        .file(new MockMultipartFile("archivos", "falso.png", "image/png", "invalido".getBytes()))
                        .header("Authorization", usuario))
                .andExpect(status().isBadRequest());
        assertEquals(2, jdbc.queryForObject("SELECT count(*) FROM evidenciasolicitud WHERE idsolicitud=?", Integer.class, solicitudId));
        try (var archivos = Files.list(Path.of(System.getenv("CASILDA_EVIDENCIAS_TEST_DIRECTORY")))) {
            assertEquals(2, archivos.count());
        }

        mockMvc.perform(delete("/solicitudes/acompanamiento/{id}", solicitudId).header("Authorization", admin))
                .andExpect(status().isNoContent());
        assertEquals(0, jdbc.queryForObject("SELECT count(*) FROM evidenciasolicitud WHERE idsolicitud=?", Integer.class, solicitudId));
        try (var archivos = Files.list(Path.of(System.getenv("CASILDA_EVIDENCIAS_TEST_DIRECTORY")))) {
            assertEquals(0, archivos.count());
        }
    }
}
