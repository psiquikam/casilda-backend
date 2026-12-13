package co.edu.udea.casilda.integration;

import jakarta.servlet.MultipartConfigElement;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.autoconfigure.jdbc.DataSourceAutoConfiguration;
import org.springframework.boot.autoconfigure.orm.jpa.HibernateJpaAutoConfiguration;
import org.springframework.boot.autoconfigure.security.servlet.SecurityAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

@SpringBootTest(classes = ReporteMultipartHttpTest.App.class,
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class ReporteMultipartHttpTest {

    @Autowired private TestRestTemplate http;
    @Autowired private MultipartConfigElement multipartConfig;

    @Test
    void admiteCienMebibytesEnArchivosMasLaSobrecargaMultipart() {
        MultiValueMap<String, Object> partes = new LinkedMultiValueMap<>();
        HttpHeaders json = new HttpHeaders();
        json.setContentType(MediaType.APPLICATION_JSON);
        partes.add("reporte", new HttpEntity<>("{}", json));
        for (int mib : new int[]{25, 25, 25, 25}) {
            ByteArrayResource archivo = new ByteArrayResource(new byte[mib * 1024 * 1024]) {
                @Override public String getFilename() {
                    return "prueba.pdf";
                }
            };
            partes.add("evidencias", archivo);
        }
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.MULTIPART_FORM_DATA);

        var response = http.postForEntity("/prueba-multipart",
                new HttpEntity<>(partes, headers), String.class);

        assertEquals(101L * 1024 * 1024, multipartConfig.getMaxRequestSize());
        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertEquals(Long.toString(100L * 1024 * 1024), response.getBody());
    }

    @Configuration(proxyBeanMethods = false)
    @EnableAutoConfiguration(exclude = {DataSourceAutoConfiguration.class,
            HibernateJpaAutoConfiguration.class, SecurityAutoConfiguration.class})
    @RestController
    static class App {
        @PostMapping(value = "/prueba-multipart", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
        long recibir(@RequestPart("evidencias") List<MultipartFile> archivos) {
            return archivos.stream().mapToLong(MultipartFile::getSize).sum();
        }
    }
}
