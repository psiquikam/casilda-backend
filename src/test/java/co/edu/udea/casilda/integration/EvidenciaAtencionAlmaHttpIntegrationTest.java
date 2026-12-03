package co.edu.udea.casilda.integration;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.FileSystemResource;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.test.context.TestPropertySource;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;

import javax.sql.DataSource;

import static org.junit.jupiter.api.Assertions.assertEquals;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@TestPropertySource(properties = "app.reportes.evidencias.directorio=target/test-uploads/evidencias-alma-http")
class EvidenciaAtencionAlmaHttpIntegrationTest extends IntegrationTestBase {
    @LocalServerPort private int port;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private DataSource dataSource;
    @Autowired private TestRestTemplate http;

    @BeforeEach
    void preparar() {
        jdbc.execute("SELECT setval(pg_get_serial_sequence('endpoint','id'), (SELECT MAX(id) FROM endpoint))");
        new ResourceDatabasePopulator(
                new FileSystemResource("database/update_add_rol_tecnico_aph.sql"),
                new FileSystemResource("database/update_permisos_borrador_alma_aph.sql"),
                new FileSystemResource("database/update_evidencias_atencion_alma.sql")).execute(dataSource);
    }

    @Test
    void limiteDeDiezMebibytesEnElServidorMultipart() throws Exception {
        String auth = bearer("admin@udea.edu.co");
        HttpHeaders json = new HttpHeaders();
        json.set("Authorization", auth);
        json.setContentType(MediaType.APPLICATION_JSON);
        var creada = http.postForEntity(url("/alma/atenciones-aph"), new HttpEntity<>("""
                {"canalIngreso":"LLAMADA",
                 "persona":{"tipoIdentificacion":"CC","numeroIdentificacion":"1000000001"}}
                """, json), String.class);
        assertEquals(HttpStatus.CREATED, creada.getStatusCode());
        String id = objectMapper.readTree(creada.getBody()).path("idAtencion").asText();
        var subida = subir(auth, id, 10 * 1024 * 1024);
        assertEquals(HttpStatus.CREATED, subida.getStatusCode());
        String evidencia = objectMapper.readTree(subida.getBody()).path("evidencias").get(0).path("idEvidencia").asText();
        try {
            for (int tamano : new int[]{10 * 1024 * 1024 + 1, 24 * 1024 * 1024}) {
                assertEquals(HttpStatus.PAYLOAD_TOO_LARGE, subir(auth, id, tamano).getStatusCode());
            }
        } finally {
            var borrada = http.exchange(url("/alma/atenciones-aph/" + id + "/evidencias/" + evidencia),
                    HttpMethod.DELETE, new HttpEntity<>(json), String.class);
            assertEquals(HttpStatus.OK, borrada.getStatusCode());
        }
    }

    private org.springframework.http.ResponseEntity<String> subir(String auth, String id, int tamano) {
        byte[] bytes = new byte[tamano];
        System.arraycopy("%PDF-".getBytes(), 0, bytes, 0, 5);
        ByteArrayResource recurso = new ByteArrayResource(bytes) {
            @Override
            public String getFilename() {
                return "evidencia.pdf";
            }
        };
        HttpHeaders archivo = new HttpHeaders();
        archivo.setContentType(MediaType.APPLICATION_PDF);
        MultiValueMap<String, Object> partes = new LinkedMultiValueMap<>();
        partes.add("evidencias", new HttpEntity<>(recurso, archivo));
        HttpHeaders cabeceras = new HttpHeaders();
        cabeceras.set("Authorization", auth);
        cabeceras.setContentType(MediaType.MULTIPART_FORM_DATA);
        return http.postForEntity(url("/alma/atenciones-aph/" + id + "/evidencias"),
                new HttpEntity<>(partes, cabeceras), String.class);
    }

    private String url(String ruta) {
        return "http://localhost:" + port + "/api/v1" + ruta;
    }
}
