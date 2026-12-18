package co.edu.udea.casilda.integration;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.jdbc.Sql;

import java.nio.charset.StandardCharsets;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Radicación de solicitudes desde SPyB (fase F3): permisos, canal virtual, remitente, origen tomado de la sesión,
 * bandeja y asignación SPyB, evidencias y búsqueda de personas auditada. También comprueba que el Equipo de
 * Atención sigue radicando sin los campos nuevos. Requiere Docker (Testcontainers).
 */
@Sql(scripts = {"/sql/integration-seed.sql", "/sql/spyb-integration-seed.sql"}, executionPhase = Sql.ExecutionPhase.BEFORE_TEST_METHOD)
@TestPropertySource(properties = {
        "app.reportes.evidencias.directorio=target/test-uploads/evidencias-spyb-solicitudes",
        "app.seguridad.consulta-personas.limite=3"
})
class SeguridadSolicitudIntegrationTest extends IntegrationTestBase {

    private static final String CENTRAL = "spb.central@udea.edu.co";
    private static final String CENTRAL_2 = "spb.central2@udea.edu.co";
    private static final String ANALISTA = "spb.analista@udea.edu.co";
    private static final String COORDINACION = "spb.coord@udea.edu.co";
    private static final String ADMIN = "admin@udea.edu.co";
    private static final byte[] PDF = "%PDF-1.4 prueba ficticia".getBytes(StandardCharsets.US_ASCII);

    @Autowired
    private JdbcTemplate jdbc;

    private static String solicitud(final String documento, final int tipo, final int medio, final String extra) {
        return """
                {
                  "tipoSolicitudId": %d,
                  "medioSolicitudId": %d,
                  "datosSolicitante": {
                    "primerNombre": "Persona", "primerApellido": "Ficticia",
                    "tipoDocumentoId": 1, "numeroDocumento": "%s", "identidadGeneroId": 1,
                    "correos": [{ "tipoId": 1, "correo": "persona@ejemplo.invalid" }],
                    "telefonos": [{ "tipoId": 1, "telefono": "3000000000" }]
                  },
                  "descripcionHechos": "Descripción ficticia para pruebas."%s
                }""".formatted(tipo, medio, documento, extra);
    }

    private static final String VIRTUAL_WHATSAPP =
            ", \"canalVirtual\": \"WHATSAPP\", \"contactoVirtualCorreo\": null, \"contactoVirtualTelefono\": \"3000000001\"";

    private long radicar(final String email, final String cuerpo) throws Exception {
        final String respuesta = mockMvc.perform(post("/solicitudes/acompanamiento").contentType(APPLICATION_JSON)
                        .content(cuerpo).header("Authorization", bearer(email)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(respuesta).get("id").asLong();
    }

    @Test
    void laCentralRadicaConCanalVirtualYLaSolicitudLlegaALaBandejaSpyb() throws Exception {
        final long id = radicar(CENTRAL, solicitud("2000000001", 1, 2, VIRTUAL_WHATSAPP));

        mockMvc.perform(get("/solicitudes/acompanamiento/{id}", id).header("Authorization", bearer(ADMIN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.origen").value("SPYB"))
                .andExpect(jsonPath("$.registradaPor").value("CENTRAL"))
                .andExpect(jsonPath("$.canalVirtual").value("WHATSAPP"))
                .andExpect(jsonPath("$.contactoVirtualTelefono").value("3000000001"));
        mockMvc.perform(get("/solicitudes/acompanamiento").header("Authorization", bearer(ADMIN)))
                .andExpect(content().string(not(containsString("3000000001"))));

        // Parte B §7: SPyB radica pero no lee listados ni expedientes del Equipo de Atención.
        mockMvc.perform(get("/solicitudes/acompanamiento").header("Authorization", bearer(CENTRAL)))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/solicitudes/acompanamiento/{id}", id).header("Authorization", bearer(CENTRAL)))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/seguridad/solicitudes-acompanamiento").param("size", "100").header("Authorization", bearer(ANALISTA)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[?(@.id == " + id + ")].actor").value(hasItem("CENTRAL")))
                .andExpect(jsonPath("$.items[?(@.id == " + id + ")].medio").value(hasItem("Virtual")))
                .andExpect(jsonPath("$.items[?(@.id == " + id + ")].documento").value(hasItem("2000000001")));
    }

    @Test
    void reglasDelCanalVirtualYDelRemitente() throws Exception {
        final String central = bearer(CENTRAL);
        mockMvc.perform(post("/solicitudes/acompanamiento").contentType(APPLICATION_JSON).header("Authorization", central)
                        .content(solicitud("2000000002", 1, 2, "")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.validationErrors.canalVirtual").value("Indique si llegó por correo o por WhatsApp."));
        mockMvc.perform(post("/solicitudes/acompanamiento").contentType(APPLICATION_JSON).header("Authorization", central)
                        .content(solicitud("2000000002", 1, 1, ", \"canalVirtual\": \"CORREO\"")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.validationErrors.canalVirtual").exists());
        mockMvc.perform(post("/solicitudes/acompanamiento").contentType(APPLICATION_JSON).header("Authorization", central)
                        .content(solicitud("2000000002", 1, 2, ", \"canalVirtual\": \"FAX\", \"contactoVirtualTelefono\": \"30a\"")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.validationErrors.canalVirtual").exists())
                .andExpect(jsonPath("$.validationErrors.contactoVirtualTelefono").exists());

        final String remitenteSinDatos = ", \"datosRemitente\": { \"primerNombre\": \"Funcionaria\", \"primerApellido\": \"Ficticia\","
                + " \"tipoDocumentoId\": 1, \"numeroDocumento\": \"71000001\", \"campusId\": 1,"
                + " \"unidadAdministrativaId\": 1, \"unidadAcademicaId\": 1, \"vinculoRolInstitucional\": \"OTRO\" }";
        mockMvc.perform(post("/solicitudes/acompanamiento").contentType(APPLICATION_JSON).header("Authorization", central)
                        .content(solicitud("2000000002", 2, 1, remitenteSinDatos)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.validationErrors['datosRemitente.vinculoRolInstitucionalOtro']").exists())
                .andExpect(jsonPath("$.validationErrors['datosRemitente.correo']").exists());

        final String remitente = ", \"datosRemitente\": { \"primerNombre\": \"Funcionaria\", \"primerApellido\": \"Ficticia\","
                + " \"tipoDocumentoId\": 1, \"numeroDocumento\": \"71000002\", \"campusId\": 1,"
                + " \"unidadAdministrativaId\": 1, \"unidadAcademicaId\": 1, \"vinculoRolInstitucional\": \"DOCENTE\","
                + " \"relacionesConLaSituacion\": [\"TESTIGO\", \"EN_NOMBRE_AFECTADA\"], \"telefono\": \"3000000002\" }";
        final long id = radicar(CENTRAL, solicitud("2000000002", 2, 1, remitente));
        mockMvc.perform(get("/solicitudes/acompanamiento/{id}", id).header("Authorization", bearer(ADMIN)))
                .andExpect(jsonPath("$.remitenteVinculoRolInstitucional").value("DOCENTE"))
                .andExpect(jsonPath("$.remitenteRelacionesConLaSituacion[0]").value("EN_NOMBRE_AFECTADA"))
                .andExpect(jsonPath("$.remitenteTelefono").value("3000000002"))
                .andExpect(jsonPath("$.remitenteCargoId").doesNotExist());
    }

    @Test
    void adminRadicaComoSeguridadConLasMismasReglasDelFormulario() throws Exception {
        mockMvc.perform(post("/solicitudes/acompanamiento").contentType(APPLICATION_JSON)
                        .header("Authorization", bearer(ADMIN))
                        .content(solicitud("2000000008", 1, 2, ", \"radicadaDesdeSeguridad\": true")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.validationErrors.canalVirtual")
                        .value("Indique si llegó por correo o por WhatsApp."));

        final long id = radicar(ADMIN, solicitud("2000000008", 1, 2,
                ", \"radicadaDesdeSeguridad\": true" + VIRTUAL_WHATSAPP));
        mockMvc.perform(get("/solicitudes/acompanamiento/{id}", id).header("Authorization", bearer(ADMIN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.origen").value("SPYB"))
                .andExpect(jsonPath("$.registradaPor").value("ADMIN"));
    }

    @Test
    void elEquipoDeAtencionSigueRadicandoSinLosCamposNuevosYElPutConservaElCanal() throws Exception {
        final String remitenteConCargo = ", \"datosRemitente\": { \"primerNombre\": \"Funcionario\", \"primerApellido\": \"Ficticio\","
                + " \"tipoDocumentoId\": 1, \"numeroDocumento\": \"71000003\", \"cargoId\": 1, \"campusId\": 1,"
                + " \"unidadAdministrativaId\": 1, \"unidadAcademicaId\": 1 }";
        final long indirecta = radicar(ADMIN, solicitud("2000000003", 2, 2, remitenteConCargo));
        mockMvc.perform(get("/solicitudes/acompanamiento/{id}", indirecta).header("Authorization", bearer(ADMIN)))
                .andExpect(jsonPath("$.origen").value("EQUIPO_ATENCION"))
                .andExpect(jsonPath("$.remitenteCargoId").value(1))
                .andExpect(jsonPath("$.canalVirtual").doesNotExist());

        final long id = radicar(CENTRAL, solicitud("2000000004", 1, 2, VIRTUAL_WHATSAPP));
        final String put = """
                {
                  "primerNombre": "Persona",
                  "correos": [{ "correo": "persona@ejemplo.invalid", "tipoId": 1 }],
                  "telefonos": [{ "telefono": "3000000000", "tipoId": 1 }],
                  "descripcionHechos": "Descripción ficticia editada.",
                  "medioSolicitudId": %d
                }""";
        mockMvc.perform(put("/solicitudes/acompanamiento/{id}", id).contentType(APPLICATION_JSON)
                        .content(put.formatted(2)).header("Authorization", bearer(ADMIN)))
                .andExpect(status().isOk());
        mockMvc.perform(get("/solicitudes/acompanamiento/{id}", id).header("Authorization", bearer(ADMIN)))
                .andExpect(jsonPath("$.canalVirtual").value("WHATSAPP"))
                .andExpect(jsonPath("$.contactoVirtualTelefono").value("3000000001"));

        mockMvc.perform(put("/solicitudes/acompanamiento/{id}", id).contentType(APPLICATION_JSON)
                        .content(put.formatted(1)).header("Authorization", bearer(ADMIN)))
                .andExpect(status().isOk());
        mockMvc.perform(get("/solicitudes/acompanamiento/{id}", id).header("Authorization", bearer(ADMIN)))
                .andExpect(jsonPath("$.canalVirtual").doesNotExist())
                .andExpect(jsonPath("$.contactoVirtualTelefono").doesNotExist());
    }

    @Test
    void laCentralYElAnalistaAsignanYQuedaEnElHistorial() throws Exception {
        final long id = radicar(CENTRAL, solicitud("2000000005", 1, 2, VIRTUAL_WHATSAPP));
        final String asignacion = """
                { "nombreCompleto": "Vigilante De Prueba", "cargo": "Supervisor de turno",
                  "correo": "vigilante@ejemplo.invalid", "celular": "3000000003" }""";

        mockMvc.perform(patch("/seguridad/solicitudes-acompanamiento/{id}/asignacion", id).contentType(APPLICATION_JSON)
                        .content(asignacion).header("Authorization", bearer(CENTRAL)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.asignacion.nombreCompleto").value("Vigilante De Prueba"))
                .andExpect(jsonPath("$.asignacion.asignadoPor").value("CENTRAL"));
        mockMvc.perform(patch("/seguridad/solicitudes-acompanamiento/{id}/asignacion", id).contentType(APPLICATION_JSON)
                        .content(asignacion.replace("Vigilante De Prueba", "Otra Persona")).header("Authorization", bearer(ANALISTA)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.asignacion.asignadoPor").value("ANALISTA"));
        mockMvc.perform(patch("/seguridad/solicitudes-acompanamiento/{id}/asignacion", id).contentType(APPLICATION_JSON)
                        .content(asignacion).header("Authorization", bearer(COORDINACION)))
                .andExpect(status().isForbidden());
        mockMvc.perform(patch("/seguridad/solicitudes-acompanamiento/{id}/asignacion", id).contentType(APPLICATION_JSON)
                        .content(asignacion.replace("3000000003", "abc")).header("Authorization", bearer(CENTRAL)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.validationErrors.celular").exists());

        final long delEquipo = radicar(ADMIN, solicitud("2000000006", 1, 1, ""));
        mockMvc.perform(patch("/seguridad/solicitudes-acompanamiento/{id}/asignacion", delEquipo).contentType(APPLICATION_JSON)
                        .content(asignacion).header("Authorization", bearer(CENTRAL)))
                .andExpect(status().isNotFound());

        assertEquals(java.util.List.of("SOLICITUD_RADICADA", "SOLICITUD_ASIGNADA", "SOLICITUD_ASIGNADA"), jdbc.queryForList(
                "SELECT accion FROM eventoseguridad WHERE referencia = ? ORDER BY id", String.class, "SOL-" + id));
        mockMvc.perform(get("/seguridad/solicitudes-acompanamiento").param("asignada", "false").param("size", "100")
                        .header("Authorization", bearer(ANALISTA)))
                .andExpect(jsonPath("$.items[?(@.id == " + id + ")]").isEmpty());
    }

    @Test
    void soloQuienRadicaAdjuntaYElEquipoDescarga() throws Exception {
        final long id = radicar(CENTRAL, solicitud("2000000007", 1, 2, VIRTUAL_WHATSAPP));
        final MockMultipartFile pdf = new MockMultipartFile("archivos", "soporte.pdf", "application/pdf", PDF);

        final String cuerpo = mockMvc.perform(multipart("/solicitudes/acompanamiento/{id}/evidencias", id).file(pdf)
                        .header("Authorization", bearer(CENTRAL)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$[0].nombre").value("soporte.pdf"))
                .andExpect(jsonPath("$[0].tamanoBytes").value(PDF.length))
                .andReturn().getResponse().getContentAsString();
        final long idEvidencia = objectMapper.readTree(cuerpo).get(0).get("id").asLong();

        mockMvc.perform(multipart("/solicitudes/acompanamiento/{id}/evidencias", id).file(pdf)
                        .header("Authorization", bearer(CENTRAL_2)))
                .andExpect(status().isNotFound());
        mockMvc.perform(multipart("/solicitudes/acompanamiento/{id}/evidencias", id)
                        .file(new MockMultipartFile("archivos", "audio.mp3", "audio/mpeg", new byte[]{1, 2, 3}))
                        .header("Authorization", bearer(CENTRAL)))
                .andExpect(status().isBadRequest());

        mockMvc.perform(get("/solicitudes/acompanamiento/{id}/evidencias/{e}/descarga", id, idEvidencia).header("Authorization", bearer(ADMIN)))
                .andExpect(status().isOk())
                .andExpect(content().bytes(PDF));
        mockMvc.perform(get("/solicitudes/acompanamiento/{id}/evidencias", id).header("Authorization", bearer(ADMIN)))
                .andExpect(jsonPath("$[0].nombre").value("soporte.pdf"));
        mockMvc.perform(get("/solicitudes/acompanamiento/{id}/evidencias", id).header("Authorization", bearer(CENTRAL)))
                .andExpect(status().isForbidden());
    }

    @Test
    void laBusquedaDePersonasDesdeSpybQuedaRegistradaYTieneLimite() throws Exception {
        jdbc.update("DELETE FROM limiteconsultaseguridad");
        final String central = bearer(CENTRAL_2);
        final int antes = jdbc.queryForObject(
                "SELECT COUNT(*) FROM eventoseguridad WHERE accion = 'CONSULTA_PERSONA'", Integer.class);

        mockMvc.perform(get("/personas/documento/{doc}", "100000001").param("tipoDocumentoId", "1").header("Authorization", central))
                .andExpect(status().isOk());
        mockMvc.perform(get("/personas/documento/{doc}", "999999999").param("tipoDocumentoId", "1").header("Authorization", central))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/personas/documento/{doc}", "100000001").header("Authorization", central))
                .andExpect(status().isOk());
        mockMvc.perform(get("/personas/documento/{doc}", "100000001").header("Authorization", central))
                .andExpect(status().isTooManyRequests());

        assertEquals(antes + 3, jdbc.queryForObject(
                "SELECT COUNT(*) FROM eventoseguridad WHERE accion = 'CONSULTA_PERSONA'", Integer.class));
        mockMvc.perform(get("/personas/documento/{doc}", "100000001").header("Authorization", bearer(ADMIN)))
                .andExpect(status().isOk());
        assertEquals(antes + 3, jdbc.queryForObject(
                "SELECT COUNT(*) FROM eventoseguridad WHERE accion = 'CONSULTA_PERSONA'", Integer.class));
    }
}
