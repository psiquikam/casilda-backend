package co.edu.udea.casilda.integration;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.jdbc.Sql;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.hamcrest.Matchers.greaterThanOrEqualTo;
import static org.hamcrest.Matchers.hasItem;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Gestión del analista (fase F4): entrada a revisión al abrir la ficha, observaciones acumulativas, sugerencias,
 * decisiones solo del analista sobre registros abiertos y {@code crear-caso} hacia la bandeja del Equipo de
 * Atención. Requiere Docker (Testcontainers).
 */
@Sql(scripts = {"/sql/integration-seed.sql", "/sql/spyb-integration-seed.sql"}, executionPhase = Sql.ExecutionPhase.BEFORE_TEST_METHOD)
class SeguridadGestionIntegrationTest extends IntegrationTestBase {

    private static final String CENTRAL = "spb.central@udea.edu.co";
    private static final String CENTRAL_2 = "spb.central2@udea.edu.co";
    private static final String ANALISTA = "spb.analista@udea.edu.co";
    private static final String COORDINACION = "spb.coord@udea.edu.co";
    private static final String DOCUMENTO_CON_CASO = "100000001";
    private static final AtomicInteger DOCUMENTOS = new AtomicInteger(3_000_000);

    @Autowired
    private JdbcTemplate jdbc;

    /** Caso existente para la persona 100 de integration-seed.sql (documento 100000001). */
    @BeforeEach
    void casoExistente() {
        jdbc.update("INSERT INTO estadocita (id,nombre) VALUES (9301,'Atendida prueba SPyB') ON CONFLICT (id) DO NOTHING");
        jdbc.update("INSERT INTO regimen (id,nombre) VALUES (9301,'Prueba SPyB') ON CONFLICT (id) DO NOTHING");
        jdbc.update("INSERT INTO eps (id,nombre) VALUES (9301,'Prueba SPyB') ON CONFLICT (id) DO NOTHING");
        jdbc.update("INSERT INTO cita (id,idsolicitudatencion,fecha,idestadocita) VALUES (9301,100,CURRENT_TIMESTAMP,9301) ON CONFLICT (id) DO NOTHING");
        jdbc.update("""
                INSERT INTO caso (id,codigo,idcita,ididentidadgenero,idregimen,ideps,fechacreacion)
                VALUES (9301,'CAS-SPYB-9301',9301,1,9301,9301,CURRENT_TIMESTAMP) ON CONFLICT (id) DO NOTHING
                """);
    }

    private static String registro(final String rol, final String documento, final String contrapartes) {
        return """
                {
                  "tipoRegistroCodigo": "NOVEDAD", "canalRecepcionCodigo": "PRESENCIAL",
                  "lugarHechos": "Bloque ficticio 99", "descripcionHechos": "Relato ficticio de prueba.",
                  "rolPersonaCodigo": "%s",
                  "persona": { "tipoIdentificacionId": 1, "numeroDocumento": "%s",
                               "primerNombre": "Persona", "primerApellido": "Ficticia", "telefono": "3000000009" },
                  "reportante": { "cedula": "70000001", "nombre": "Supervisor ficticio" },
                  "consentimientoRutaVioleta": { "lecturaConsentimiento": true, "autorizaActivacionRuta": true }%s
                }""".formatted(rol, documento, contrapartes);
    }

    private long crear(final String rol, final String documento, final String contrapartes) throws Exception {
        final String cuerpo = mockMvc.perform(post("/seguridad/registros").contentType(APPLICATION_JSON)
                        .content(registro(rol, documento, contrapartes)).header("Authorization", bearer(CENTRAL)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(cuerpo).get("id").asLong();
    }

    private long crear() throws Exception {
        return crear("VICTIMA", String.valueOf(DOCUMENTOS.incrementAndGet()), "");
    }

    private List<String> eventos(final long id) {
        return jdbc.queryForList("SELECT accion FROM eventoseguridad WHERE idregistroseguridad = ? ORDER BY id", String.class, id);
    }

    @Test
    void elAnalistaAbreLaFichaYEntraARevisionOSugerenciaSegunElDocumento() throws Exception {
        final long sinCaso = crear();
        mockMvc.perform(get("/seguridad/registros/{id}", sinCaso).header("Authorization", bearer(COORDINACION)))
                .andExpect(jsonPath("$.estado").value("NUEVO"));
        mockMvc.perform(get("/seguridad/registros/{id}", sinCaso).header("Authorization", bearer(ANALISTA)))
                .andExpect(jsonPath("$.estado").value("EN_REVISION"));
        mockMvc.perform(get("/seguridad/registros/{id}", sinCaso).header("Authorization", bearer(ANALISTA)))
                .andExpect(jsonPath("$.estado").value("EN_REVISION"));
        assertEquals(List.of("CREACION", "CONSULTA_FICHA", "REVISION_INICIADA", "CONSULTA_FICHA"), eventos(sinCaso));

        final long conCaso = crear("VICTIMA", DOCUMENTO_CON_CASO, "");
        mockMvc.perform(get("/seguridad/registros/{id}", conCaso).header("Authorization", bearer(ANALISTA)))
                .andExpect(jsonPath("$.estado").value("PENDIENTE_VINCULACION"));
        mockMvc.perform(get("/seguridad/casos/sugerencias-vinculacion").param("numeroDocumento", DOCUMENTO_CON_CASO)
                        .header("Authorization", bearer(ANALISTA)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].codigoCaso", hasItem("CAS-SPYB-9301")));
        mockMvc.perform(get("/seguridad/casos/sugerencias-vinculacion").param("numeroDocumento", DOCUMENTO_CON_CASO)
                        .header("Authorization", bearer(CENTRAL)))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/seguridad/analista/conteos").header("Authorization", bearer(ANALISTA)))
                .andExpect(jsonPath("$.enRevision", greaterThanOrEqualTo(1)))
                .andExpect(jsonPath("$.pendienteVinculacion", greaterThanOrEqualTo(1)))
                .andExpect(jsonPath("$.camaras").value(0));
        mockMvc.perform(get("/seguridad/analista/bandeja").param("pestana", "PENDIENTE_VINCULACION").param("size", "100")
                        .header("Authorization", bearer(ANALISTA)))
                .andExpect(jsonPath("$.items[*].id", hasItem(Math.toIntExact(conCaso))));
        mockMvc.perform(get("/seguridad/analista/bandeja").param("pestana", "CAMARAS").header("Authorization", bearer(ANALISTA)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void lasObservacionesSeAcumulanConSuAutorYOrigen() throws Exception {
        final long id = crear();
        mockMvc.perform(post("/seguridad/registros/{id}/observaciones", id).contentType(APPLICATION_JSON)
                        .content("{\"texto\":\"Observación ficticia de la Central.\",\"origen\":\"ANALISTA\"}")
                        .header("Authorization", bearer(CENTRAL)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.observaciones[0].origen").value("CENTRAL"))
                .andExpect(jsonPath("$.estado").value("NUEVO"));
        mockMvc.perform(post("/seguridad/registros/{id}/observaciones", id).contentType(APPLICATION_JSON)
                        .content("{\"texto\":\"Observación ficticia del analista.\"}").header("Authorization", bearer(ANALISTA)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.observaciones.length()").value(2))
                .andExpect(jsonPath("$.observaciones[1].autor").value("Analista de prueba"))
                .andExpect(jsonPath("$.observaciones[0].texto").value("Observación ficticia de la Central."))
                .andExpect(jsonPath("$.estado").value("EN_REVISION"));

        mockMvc.perform(post("/seguridad/registros/{id}/observaciones", id).contentType(APPLICATION_JSON)
                        .content("{\"texto\":\"Ajena.\"}").header("Authorization", bearer(CENTRAL_2)))
                .andExpect(status().isNotFound());
        mockMvc.perform(post("/seguridad/registros/{id}/observaciones", id).contentType(APPLICATION_JSON)
                        .content("{\"texto\":\"Coordinación.\"}").header("Authorization", bearer(COORDINACION)))
                .andExpect(status().isForbidden());
    }

    @Test
    void lasDecisionesSonDelAnalistaYSoloSobreRegistrosAbiertos() throws Exception {
        final long vinculado = crear();
        final String vincular = "{\"idCaso\": 9301, \"criterioJustificacion\": \"Coincide el lugar y la persona.\"}";
        mockMvc.perform(post("/seguridad/registros/{id}/vincular-caso", vinculado).contentType(APPLICATION_JSON)
                        .content(vincular).header("Authorization", bearer(CENTRAL)))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/seguridad/registros/{id}/vincular-caso", vinculado).contentType(APPLICATION_JSON)
                        .content(vincular.replace("9301", "999999")).header("Authorization", bearer(ANALISTA)))
                .andExpect(status().isNotFound());
        mockMvc.perform(post("/seguridad/registros/{id}/vincular-caso", vinculado).contentType(APPLICATION_JSON)
                        .content(vincular).header("Authorization", bearer(ANALISTA)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("VINCULADO_CASO"))
                .andExpect(jsonPath("$.codigoCaso").value("CAS-SPYB-9301"))
                .andExpect(jsonPath("$.usuarioVinculacion").value("Analista de prueba"));
        mockMvc.perform(post("/seguridad/registros/{id}/declarar-independiente", vinculado).contentType(APPLICATION_JSON)
                        .content("{\"motivo\": \"No corresponde a violencia de género.\"}").header("Authorization", bearer(ANALISTA)))
                .andExpect(status().isConflict());

        final long independiente = crear();
        mockMvc.perform(post("/seguridad/registros/{id}/declarar-independiente", independiente).contentType(APPLICATION_JSON)
                        .content("{\"motivo\": \"No corresponde a violencia de género.\"}").header("Authorization", bearer(ANALISTA)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("ACTUACION_INDEPENDIENTE"))
                .andExpect(jsonPath("$.criterioVinculacion").value("No corresponde a violencia de género."));

        final long subsanar = crear();
        mockMvc.perform(post("/seguridad/registros/{id}/solicitar-subsanacion", subsanar).contentType(APPLICATION_JSON)
                        .content("{\"motivoSubsanacion\": \"Falta el lugar exacto de los hechos.\"}").header("Authorization", bearer(ANALISTA)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("SUBSANACION_REQUERIDA"))
                .andExpect(jsonPath("$.solicitaSubsanacion").value(true))
                .andExpect(jsonPath("$.motivoSubsanacion").value("Falta el lugar exacto de los hechos."));
        assertEquals(List.of("CREACION", "SUBSANACION_SOLICITADA"), eventos(subsanar));
    }

    @Test
    void crearCasoRadicaLaSolicitudEnElEquipoDeAtencion() throws Exception {
        final String documento = String.valueOf(DOCUMENTOS.incrementAndGet());
        final long id = crear("VICTIMA", documento, """
                , "contrapartes": { "presuntoAgresor": { "encontradaEnLugar": true, "datosCapturados": true,
                                                          "persona": { "nombreCompleto": "Agresor ficticio" } } }""");

        mockMvc.perform(post("/seguridad/registros/{id}/crear-caso", id).contentType(APPLICATION_JSON)
                        .content("{\"esVbg\": true, \"categorias\": []}").header("Authorization", bearer(ANALISTA)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.validationErrors.categorias").exists());
        final String cuerpo = mockMvc.perform(post("/seguridad/registros/{id}/crear-caso", id).contentType(APPLICATION_JSON)
                        .content("{\"esVbg\": true, \"categorias\": [\"psicologica\", \"acoso-sexual\"]}")
                        .header("Authorization", bearer(ANALISTA)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.estado").value("CASO_SOLICITADO"))
                .andExpect(jsonPath("$.clasificacionVbg.categorias[1]").value("acoso-sexual"))
                .andExpect(jsonPath("$.idCaso").doesNotExist())
                .andReturn().getResponse().getContentAsString();
        final long idSolicitud = objectMapper.readTree(cuerpo).get("idSolicitud").asLong();

        mockMvc.perform(get("/solicitudes/acompanamiento/{id}", idSolicitud).header("Authorization", bearer("admin@udea.edu.co")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.origen").value("SPYB"))
                .andExpect(jsonPath("$.registradaPor").value("ANALISTA"))
                .andExpect(jsonPath("$.numeroDocumento").value(documento))
                .andExpect(jsonPath("$.agresorNombre").value("Agresor ficticio"))
                .andExpect(jsonPath("$.telefonos[0].telefono").value("3000000009"));
        mockMvc.perform(post("/seguridad/registros/{id}/crear-caso", id).contentType(APPLICATION_JSON)
                        .content("{\"esVbg\": false}").header("Authorization", bearer(ANALISTA)))
                .andExpect(status().isConflict());

        // Cuando el Equipo de Atención abre el caso desde esa solicitud, la ficha lo muestra.
        jdbc.update("INSERT INTO cita (id,idsolicitudatencion,fecha,idestadocita) VALUES (9302,?,CURRENT_TIMESTAMP,9301)", idSolicitud);
        jdbc.update("INSERT INTO caso (id,codigo,idcita,ididentidadgenero,idregimen,ideps,fechacreacion) "
                + "VALUES (9302,'CAS-SPYB-9302',9302,1,9301,9301,CURRENT_TIMESTAMP)");
        mockMvc.perform(get("/seguridad/registros/{id}", id).header("Authorization", bearer(ANALISTA)))
                .andExpect(jsonPath("$.codigoCaso").value("CAS-SPYB-9302"));

        final long agresorSinVictima = crear("PRESUNTO_AGRESOR", String.valueOf(DOCUMENTOS.incrementAndGet()), "");
        mockMvc.perform(post("/seguridad/registros/{id}/crear-caso", agresorSinVictima).contentType(APPLICATION_JSON)
                        .content("{\"esVbg\": false}").header("Authorization", bearer(ANALISTA)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.validationErrors.victima").exists());
    }
}
