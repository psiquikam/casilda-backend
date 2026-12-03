package co.edu.udea.casilda.integration;

import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.FileSystemResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.transaction.annotation.Transactional;

import javax.sql.DataSource;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.hamcrest.Matchers.hasSize;
import static org.junit.jupiter.api.Assertions.assertEquals;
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
        mockMvc.perform(get("/alma/derivaciones/internas").header("Authorization", profesional)
                        .param("tipoContexto", "ATENCION_APH").param("idContexto", "ALMA-2091-000001"))
                .andExpect(status().isForbidden());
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
        mockMvc.perform(get("/alma/rutas-externas").header("Authorization", bearer("revisor@udea.edu.co"))
                        .param("tipoContexto", "CASO").param("idContexto", "CAS-2091-000001"))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/alma/rutas-externas").header("Authorization", profesional)
                        .param("tipoContexto", "CASO").param("idContexto", "CAS-INEXISTENTE"))
                .andExpect(status().isNotFound());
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
