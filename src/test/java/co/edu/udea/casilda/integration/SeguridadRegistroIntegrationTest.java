package co.edu.udea.casilda.integration;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.jdbc.Sql;

import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.matchesPattern;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Registros SPyB de punta a punta: rutas en {@code endpoint}, roles reales en el JWT, visibilidad por perfil,
 * historial append-only y evidencias. Requiere Docker (Testcontainers).
 */
@Sql(scripts = {"/sql/integration-seed.sql", "/sql/spyb-integration-seed.sql"}, executionPhase = Sql.ExecutionPhase.BEFORE_TEST_METHOD)
@TestPropertySource(properties = "app.reportes.evidencias.directorio=target/test-uploads/evidencias-spyb")
class SeguridadRegistroIntegrationTest extends IntegrationTestBase {

    private static final String CENTRAL = "spb.central@udea.edu.co";
    private static final String CENTRAL_2 = "spb.central2@udea.edu.co";
    private static final String ANALISTA = "spb.analista@udea.edu.co";
    private static final byte[] PDF = "%PDF-1.4 prueba ficticia".getBytes(StandardCharsets.US_ASCII);

    @Autowired
    private JdbcTemplate jdbc;

    private static final String REGISTRO_VALIDO = """
            {
              "tipoRegistroCodigo": "NOVEDAD",
              "canalRecepcionCodigo": "TELEFONO_219_64_19",
              "fechaHoraHechos": "2026-11-13T10:15:00-05:00",
              "campusId": 1,
              "lugarHechos": "Bloque ficticio 99",
              "descripcionHechos": "Relato ficticio de prueba.",
              "rolPersonaCodigo": "VICTIMA",
              "persona": { "tipoIdentificacionId": 1, "numeroDocumento": "1000000001",
                           "primerNombre": "Persona", "primerApellido": "Ficticia", "vinculoUdeAId": 1 },
              "reportante": { "cedula": "70000001", "nombre": "Supervisor ficticio", "cargo": "Supervisor" },
              "consentimientoRutaVioleta": { "lecturaConsentimiento": true, "autorizaActivacionRuta": true },
              "contrapartes": {
                "presuntoAgresor": { "encontradaEnLugar": true, "datosCapturados": true,
                                     "persona": { "nombreCompleto": "Agresor ficticio" } }
              },
              "actuacion": { "descripcion": "Se acompaña a la persona.", "acompanamientoPreventivo": "SI",
                             "apoyoAdicional": "NO", "informoCentral": "NO_APLICA", "tieneEvidencias": true,
                             "tiposEvidencia": ["FOTOGRAFIAS"], "camaras": "PENDIENTE_VERIFICACION" },
              "observacionesCentral": "Observación ficticia."
            }""";

    private long crear(final String email) throws Exception {
        final String cuerpo = mockMvc.perform(post("/seguridad/registros").contentType(APPLICATION_JSON)
                        .content(REGISTRO_VALIDO).header("Authorization", bearer(email)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.consecutivo", matchesPattern("SPB-\\d{4}-\\d{5}")))
                .andExpect(jsonPath("$.estado").value("NUEVO"))
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(cuerpo).get("id").asLong();
    }

    @Test
    void centralRegistraYLaFichaConservaLoEnviadoConDatosDeLaSesion() throws Exception {
        final long id = crear(CENTRAL);

        mockMvc.perform(get("/seguridad/registros/{id}", id).header("Authorization", bearer(CENTRAL)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tipoRegistroNombre").value("Novedad de seguridad"))
                .andExpect(jsonPath("$.origen").value("CENTRAL"))
                .andExpect(jsonPath("$.usuarioCreacion").value(CENTRAL))
                .andExpect(jsonPath("$.persona.nombreCompleto").value("Persona Ficticia"))
                .andExpect(jsonPath("$.persona.tipoIdentificacionNombre").value("Cédula"))
                .andExpect(jsonPath("$.contrapartes.presuntoAgresor.persona.nombreCompleto").value("Agresor ficticio"))
                .andExpect(jsonPath("$.contrapartes.victima").doesNotExist())
                .andExpect(jsonPath("$.consentimientoRutaVioleta.funcionarioLectura").value("Operadora Central de prueba"))
                .andExpect(jsonPath("$.actuacion.tiposEvidencia[0]").value("FOTOGRAFIAS"))
                .andExpect(jsonPath("$.actuacion.camaras").value("PENDIENTE_VERIFICACION"))
                .andExpect(jsonPath("$.fechaHoraHechos").value("2026-11-13T10:15:00-05:00"));

        assertEquals(List.of("CREACION", "CONSULTA_FICHA"), jdbc.queryForList(
                "SELECT accion FROM eventoseguridad WHERE idregistroseguridad = ? ORDER BY id", String.class, id));
        assertEquals("Operadora Central de prueba", jdbc.queryForObject(
                "SELECT actor FROM eventoseguridad WHERE idregistroseguridad = ? AND accion = 'CREACION'", String.class, id));
    }

    @Test
    void erroresDeNegocioSeRespondenPorCampo() throws Exception {
        final JsonNode cuerpo = objectMapper.readTree(REGISTRO_VALIDO);
        ((com.fasterxml.jackson.databind.node.ObjectNode) cuerpo).put("tipoRegistroCodigo", "INVENTADO");
        ((com.fasterxml.jackson.databind.node.ObjectNode) cuerpo).put("fechaHoraHechos", "13/11/2026");
        ((com.fasterxml.jackson.databind.node.ObjectNode) cuerpo.get("consentimientoRutaVioleta"))
                .put("lecturaConsentimiento", false);
        ((com.fasterxml.jackson.databind.node.ObjectNode) cuerpo.get("contrapartes"))
                .putObject("victima").put("encontradaEnLugar", false);

        mockMvc.perform(post("/seguridad/registros").contentType(APPLICATION_JSON)
                        .content(cuerpo.toString()).header("Authorization", bearer(CENTRAL)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.validationErrors.tipoRegistroCodigo").exists())
                .andExpect(jsonPath("$.validationErrors.fechaHoraHechos").exists())
                .andExpect(jsonPath("$.validationErrors['consentimientoRutaVioleta.autorizaActivacionRuta']").exists())
                .andExpect(jsonPath("$.validationErrors['contrapartes.victima']").exists());
    }

    @Test
    void laCentralSoloVeLoSuyoYElAnalistaVeTodo() throws Exception {
        final long id = crear(CENTRAL);
        final int idInt = Math.toIntExact(id);

        mockMvc.perform(get("/seguridad/registros/{id}", id).header("Authorization", bearer(CENTRAL_2)))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/seguridad/registros").param("size", "100").header("Authorization", bearer(CENTRAL_2)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[*].id", not(hasItem(idInt))));

        mockMvc.perform(get("/seguridad/registros").param("pestana", "NUEVOS").param("size", "100")
                        .header("Authorization", bearer(ANALISTA)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[*].id", hasItem(idInt)));
        mockMvc.perform(get("/seguridad/registros/{id}", id).header("Authorization", bearer(ANALISTA)))
                .andExpect(status().isOk());
        mockMvc.perform(get("/seguridad/registros").param("propios", "true").param("size", "100")
                        .header("Authorization", bearer(ANALISTA)))
                .andExpect(jsonPath("$.items[*].id", not(hasItem(idInt))));

        mockMvc.perform(get("/seguridad/registros").header("Authorization", bearer("profesional@udea.edu.co")))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/seguridad/registros").param("pestana", "OTRA").header("Authorization", bearer(ANALISTA)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void soloQuienRegistraAdjuntaYLasDescargasQuedanEnElHistorial() throws Exception {
        final long id = crear(CENTRAL);
        final MockMultipartFile pdf = new MockMultipartFile("archivos", "soporte.pdf", "application/pdf", PDF);

        final String cuerpo = mockMvc.perform(multipart("/seguridad/registros/{id}/evidencias", id).file(pdf)
                        .header("Authorization", bearer(CENTRAL)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$[0].nombre").value("soporte.pdf"))
                .andReturn().getResponse().getContentAsString();
        final long idEvidencia = objectMapper.readTree(cuerpo).get(0).get("id").asLong();

        mockMvc.perform(multipart("/seguridad/registros/{id}/evidencias", id).file(pdf)
                        .header("Authorization", bearer(ANALISTA)))
                .andExpect(status().isForbidden());
        mockMvc.perform(multipart("/seguridad/registros/{id}/evidencias", id)
                        .file(new MockMultipartFile("archivos", "falso.pdf", "application/pdf", "no es pdf".getBytes()))
                        .header("Authorization", bearer(CENTRAL)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.validationErrors.archivos").exists());

        var lote = multipart("/seguridad/registros/{id}/evidencias", id);
        for (int i = 0; i < 5; i++) {
            lote = lote.file(new MockMultipartFile("archivos", "extra" + i + ".pdf", "application/pdf", PDF));
        }
        mockMvc.perform(lote.header("Authorization", bearer(CENTRAL)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.validationErrors.archivos").value("Cada registro admite máximo 5 archivos."));

        mockMvc.perform(get("/seguridad/registros/{id}/evidencias/{e}", id, idEvidencia)
                        .header("Authorization", bearer(ANALISTA)))
                .andExpect(status().isOk())
                .andExpect(content().bytes(PDF));
        mockMvc.perform(get("/seguridad/registros/{id}", id).header("Authorization", bearer(ANALISTA)))
                .andExpect(jsonPath("$.actuacion.archivos[0]").value("soporte.pdf"));

        assertEquals(List.of("CREACION", "EVIDENCIA_ADJUNTA", "EVIDENCIA_DESCARGADA", "REVISION_INICIADA"), jdbc.queryForList(
                "SELECT accion FROM eventoseguridad WHERE idregistroseguridad = ? ORDER BY id", String.class, id));
    }

    @Test
    void registrosSimultaneosNoRepitenConsecutivo() throws Exception {
        final String token = bearer(CENTRAL);
        final ExecutorService pool = Executors.newFixedThreadPool(8);
        try {
            final List<Callable<String>> tareas = java.util.stream.IntStream.range(0, 16)
                    .<Callable<String>>mapToObj(i -> () -> objectMapper.readTree(mockMvc.perform(post("/seguridad/registros")
                                    .contentType(APPLICATION_JSON).content(REGISTRO_VALIDO).header("Authorization", token))
                            .andExpect(status().isCreated())
                            .andReturn().getResponse().getContentAsString()).get("consecutivo").asText())
                    .toList();
            final Set<String> consecutivos = new HashSet<>();
            for (Future<String> f : pool.invokeAll(tareas)) {
                consecutivos.add(f.get());
            }
            assertEquals(16, consecutivos.size());
        } finally {
            pool.shutdownNow();
        }
    }
}
