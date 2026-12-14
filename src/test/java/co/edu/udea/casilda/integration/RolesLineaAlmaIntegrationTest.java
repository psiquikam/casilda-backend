package co.edu.udea.casilda.integration;

import javax.sql.DataSource;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.FileSystemResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.transaction.annotation.Transactional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Catálogo de roles de Línea Alma, matriz de permisos y forma de los errores 401 y 403. */
@Transactional
class RolesLineaAlmaIntegrationTest extends IntegrationTestBase {
    @Autowired private JdbcTemplate jdbc;
    @Autowired private DataSource dataSource;

    private void scriptsAnteriores() {
        jdbc.execute("SELECT setval(pg_get_serial_sequence('endpoint','id'), (SELECT MAX(id) FROM endpoint))");
        new ResourceDatabasePopulator(
                new FileSystemResource("database/update_add_rol_tecnico_aph.sql"),
                new FileSystemResource("database/update_permisos_borrador_alma_aph.sql"),
                new FileSystemResource("database/update_permisos_triaje_alma_aph.sql"),
                new FileSystemResource("database/update_permisos_bandeja_aph.sql"),
                new FileSystemResource("database/update_permisos_derivacion_psicologia.sql"),
                new FileSystemResource("database/update_permisos_gestion_psicologia.sql"),
                new FileSystemResource("database/update_permisos_contencion_post_cierre.sql"))
                .execute(dataSource);
    }

    private int permisos(String path, String metodo, String rol) {
        return jdbc.queryForObject("""
                SELECT count(*) FROM endpointrole er
                JOIN endpoint e ON e.id=er.idendpoint JOIN rol r ON r.id=er.idrol
                WHERE e.path=? AND e.http_method=? AND r.codigo=?
                """, Integer.class, path, metodo, rol);
    }

    @Test
    void renombraTecnicoAphConservandoAsignacionesYEsIdempotente() {
        // Base anterior: el rol todavía se llama TECNICO_APH y tiene un usuario y un permiso.
        // Si otra clase dejó creado ALMA_APH, el script fusiona los dos roles; el resultado debe ser el mismo.
        jdbc.update("INSERT INTO rol (id,codigo,nombre,activo) VALUES (9950,'TECNICO_APH','Técnico APH',true)");
        jdbc.update("""
                INSERT INTO usuario (id,email,password,nombre,activo,fechacreacion,fechaactualizacion,idrol)
                SELECT 9950,'aph.anterior@example.edu.co',password,'APH anterior',true,
                       CURRENT_TIMESTAMP,CURRENT_TIMESTAMP,9950 FROM usuario WHERE id=1
                """);
        jdbc.update("INSERT INTO usuariorol (idusuario,idrol) VALUES (9950,9950)");
        jdbc.execute("SELECT setval(pg_get_serial_sequence('endpoint','id'), (SELECT MAX(id) FROM endpoint))");
        jdbc.update("""
                INSERT INTO endpoint (path,http_method,activo,publico) VALUES ('/maestros/roles','GET',true,false)
                ON CONFLICT (path,http_method) DO NOTHING
                """);
        jdbc.update("""
                INSERT INTO endpointrole (idendpoint,idrol)
                SELECT id,9950 FROM endpoint WHERE path='/maestros/roles' AND http_method='GET'
                """);

        ResourceDatabasePopulator roles = new ResourceDatabasePopulator(
                new FileSystemResource("database/update_roles_catalogo_linea_alma.sql"));
        roles.execute(dataSource);
        roles.execute(dataSource);

        assertEquals(0, jdbc.queryForObject("SELECT count(*) FROM rol WHERE codigo='TECNICO_APH'", Integer.class));
        Integer aph = jdbc.queryForObject("SELECT id FROM rol WHERE codigo='ALMA_APH'", Integer.class);
        assertEquals("Profesional APH",
                jdbc.queryForObject("SELECT nombre FROM rol WHERE codigo='ALMA_APH'", String.class));
        assertEquals(1, jdbc.queryForObject(
                "SELECT count(*) FROM usuariorol WHERE idusuario=9950 AND idrol=?", Integer.class, aph));
        assertEquals(aph, jdbc.queryForObject("SELECT idrol FROM usuario WHERE id=9950", Integer.class));
        for (String codigo : new String[]{"ALMA_APH", "ALMA_PSICOLOGIA", "ALMA_COORDINACION", "EA_COORDINACION"}) {
            assertEquals(1, jdbc.queryForObject(
                    "SELECT count(*) FROM rol WHERE codigo=? AND activo", Integer.class, codigo), codigo);
        }
        // Lo que APH leía fuera de /alma también lo leen Psicología y Coordinación.
        assertEquals(1, permisos("/maestros/roles", "GET", "ALMA_APH"));
        assertEquals(1, permisos("/maestros/roles", "GET", "ALMA_PSICOLOGIA"));
        assertEquals(1, permisos("/maestros/roles", "GET", "ALMA_COORDINACION"));
    }

    @Test
    void laMatrizSacaAProfesionalYCoordinadorYDaAccesoCompletoAAdmin() {
        scriptsAnteriores();
        ResourceDatabasePopulator roles = new ResourceDatabasePopulator(
                new FileSystemResource("database/update_roles_catalogo_linea_alma.sql"));
        roles.execute(dataSource);
        int filas = jdbc.queryForObject("""
                SELECT count(*) FROM endpointrole er JOIN endpoint e ON e.id=er.idendpoint
                WHERE e.path LIKE '/alma/%'
                """, Integer.class);
        roles.execute(dataSource);
        assertEquals(filas, jdbc.queryForObject("""
                SELECT count(*) FROM endpointrole er JOIN endpoint e ON e.id=er.idendpoint
                WHERE e.path LIKE '/alma/%'
                """, Integer.class));

        // PROFESIONAL y COORDINADOR solo conservan la remisión a APH desde sus módulos.
        assertEquals(0, jdbc.queryForObject("""
                SELECT count(*) FROM endpointrole er
                JOIN endpoint e ON e.id=er.idendpoint JOIN rol r ON r.id=er.idrol
                WHERE e.path LIKE '/alma/%' AND e.path <> '/alma/remisiones-aph'
                  AND r.codigo IN ('PROFESIONAL','COORDINADOR','USUARIO','GESTOR_CONTENIDO')
                """, Integer.class));
        assertEquals(1, permisos("/alma/remisiones-aph", "POST", "PROFESIONAL"));
        assertEquals(1, permisos("/alma/remisiones-aph", "POST", "ADMIN"));

        assertEquals(1, permisos("/alma/atenciones-aph/{idAtencion}/triaje", "PUT", "ADMIN"));
        assertEquals(1, permisos("/alma/atenciones-aph/{idAtencion}/triaje", "PUT", "ALMA_APH"));
        assertEquals(0, permisos("/alma/atenciones-aph/{idAtencion}/triaje", "PUT", "REVISOR"));
        assertEquals(1, permisos("/alma/bandeja/aph/{idAtencion}/tomar", "POST", "ADMIN"));
        assertEquals(1, permisos("/alma/contenciones-post-cierre", "POST", "ALMA_PSICOLOGIA"));
        assertEquals(1, permisos("/alma/contenciones-post-cierre", "POST", "ADMIN"));
        assertEquals(1, permisos("/alma/bandeja/psicologia/{idAtencion}/tomar", "POST", "ALMA_PSICOLOGIA"));
        assertEquals(0, permisos("/alma/bandeja/psicologia/{idAtencion}/tomar", "POST", "ALMA_COORDINACION"));
        for (String lector : new String[]{"ADMIN", "ALMA_PSICOLOGIA", "ALMA_COORDINACION", "REVISOR"}) {
            assertEquals(1, permisos("/alma/bandeja/psicologia", "GET", lector), lector);
            assertEquals(1, permisos("/alma/rutas-externas", "GET", lector), lector);
            assertEquals(1, permisos("/alma/atenciones-aph/{idAtencion}", "GET", lector), lector);
        }
        assertEquals(0, permisos("/alma/rutas-externas", "POST", "ALMA_COORDINACION"));
        assertEquals(0, permisos("/alma/rutas-externas", "POST", "REVISOR"));
        assertEquals(1, permisos("/alma/auditoria", "GET", "ALMA_COORDINACION"));
        assertEquals(0, permisos("/alma/auditoria", "GET", "REVISOR"));
    }

    @Test
    void coordinacionAlmaSoloLeeYAdminOpera() throws Exception {
        scriptsAnteriores();
        aplicarRolesLineaAlma(dataSource);
        jdbc.update("""
                INSERT INTO usuario (id,email,password,nombre,activo,fechacreacion,fechaactualizacion,idrol)
                SELECT 9951,'coordinacion.roles@example.edu.co',u.password,'Coordinación Alma',true,
                       CURRENT_TIMESTAMP,CURRENT_TIMESTAMP,r.id
                FROM usuario u JOIN rol r ON r.codigo='ALMA_COORDINACION' WHERE u.id=1
                """);
        jdbc.update("INSERT INTO usuariorol (idusuario,idrol) SELECT 9951,id FROM rol WHERE codigo='ALMA_COORDINACION'");
        String coordinacion = bearer("coordinacion.roles@example.edu.co");
        String admin = bearer("admin@udea.edu.co");

        String id = objectMapper.readTree(mockMvc.perform(post("/alma/atenciones-aph")
                        .header("Authorization", admin).contentType(APPLICATION_JSON).content("""
                                {"canalIngreso":"LLAMADA","motivoConsulta":"Motivo de prueba",
                                 "persona":{"tipoIdentificacion":"CC","numeroIdentificacion":"1000000001",
                                            "telefonoPrincipal":"3001234567"}}
                                """))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString())
                .path("idAtencion").asText();
        // ADMIN registra el triaje de una atención propia.
        mockMvc.perform(put("/alma/atenciones-aph/{id}/triaje", id).header("Authorization", admin)
                        .contentType(APPLICATION_JSON).content("{\"version\":1,\"triaje\":\"MEDIO\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.triaje").value("MEDIO"));

        mockMvc.perform(get("/alma/atenciones-aph/{id}", id).header("Authorization", coordinacion))
                .andExpect(status().isOk());
        mockMvc.perform(get("/alma/bandeja/aph").header("Authorization", coordinacion))
                .andExpect(status().isOk());
        mockMvc.perform(get("/alma/bandeja/psicologia").header("Authorization", coordinacion))
                .andExpect(status().isOk());
        mockMvc.perform(post("/alma/atenciones-aph").header("Authorization", coordinacion)
                        .contentType(APPLICATION_JSON).content("{}"))
                .andExpect(status().isForbidden())
                .andExpect(content().contentTypeCompatibleWith(APPLICATION_JSON))
                .andExpect(jsonPath("$.codigo").value("SIN_PERMISO"))
                .andExpect(jsonPath("$.mensaje").isNotEmpty())
                .andExpect(jsonPath("$.detalles").exists());
        mockMvc.perform(post("/alma/bandeja/psicologia/{id}/tomar", id).header("Authorization", coordinacion)
                        .contentType(APPLICATION_JSON).content("{\"version\":2}"))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.codigo").value("SIN_PERMISO"));

        // El COORDINADOR genérico queda fuera de Línea Alma.
        mockMvc.perform(get("/alma/bandeja/aph").header("Authorization", bearer("coordinador@udea.edu.co")))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.codigo").value("SIN_PERMISO"));
        mockMvc.perform(get("/alma/bandeja/psicologia").header("Authorization", bearer("coordinador@udea.edu.co")))
                .andExpect(status().isForbidden());
    }

    @Test
    void sinTokenOConTokenInvalidoResponde401ConCuerpo() throws Exception {
        mockMvc.perform(get("/alma/bandeja/aph"))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(APPLICATION_JSON))
                .andExpect(jsonPath("$.codigo").value("NO_AUTENTICADO"))
                .andExpect(jsonPath("$.mensaje").isNotEmpty())
                .andExpect(jsonPath("$.detalles").exists());
        mockMvc.perform(get("/alma/bandeja/aph").header("Authorization", "Bearer no-es-un-token"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.codigo").value("NO_AUTENTICADO"));
        // Fuera de Línea Alma la respuesta tiene la misma forma.
        mockMvc.perform(get("/maestros/paises"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.codigo").value("NO_AUTENTICADO"));
        mockMvc.perform(get("/usuarios").header("Authorization", bearer("user@udea.edu.co")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.codigo").value("SIN_PERMISO"));
    }
}
