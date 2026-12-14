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
                new FileSystemResource("database/update_permisos_contencion_post_cierre.sql"),
                // Tablas que no son entidades y que las bandejas consultan.
                new FileSystemResource("database/migration_primer_contacto_psicologia.sql"))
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
        // REVISOR es auditor: lee la auditoría igual que Coordinación, y nadie más fuera de ADMIN.
        assertEquals(1, permisos("/alma/auditoria", "GET", "REVISOR"));
        assertEquals(1, permisos("/alma/auditoria", "GET", "ADMIN"));
        assertEquals(0, permisos("/alma/auditoria", "GET", "ALMA_PSICOLOGIA"));
        assertEquals(0, permisos("/alma/auditoria", "GET", "ALMA_APH"));
    }

    @Test
    void coordinacionAlmaSoloLeeYAdminOpera() throws Exception {
        scriptsAnteriores();
        aplicarRolesLineaAlma(dataSource);
        // Se usa un usuario de la siembra (ya confirmado en la base): el límite de consultas de la bandeja
        // escribe en una transacción aparte y no vería un usuario creado dentro de esta prueba.
        jdbc.update("INSERT INTO usuariorol (idusuario,idrol) SELECT 6,id FROM rol WHERE codigo='ALMA_COORDINACION'");
        String coordinacion = bearer("gestor@udea.edu.co");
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
    void adminAsignaLosRolesDeLineaAlmaDesdeLaGestionDeUsuarios() throws Exception {
        scriptsAnteriores();
        aplicarRolesLineaAlma(dataSource);
        String admin = bearer("admin@udea.edu.co");

        // El catálogo de roles que usa la pantalla de usuarios trae los de Línea Alma.
        var catalogo = objectMapper.readTree(mockMvc.perform(get("/maestros/roles").header("Authorization", admin))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        java.util.Map<String, Integer> ids = new java.util.HashMap<>();
        catalogo.forEach(rol -> ids.put(rol.path("codigo").asText(), rol.path("id").asInt()));
        for (String codigo : new String[]{"ALMA_APH", "ALMA_PSICOLOGIA", "ALMA_COORDINACION", "REVISOR"}) {
            assertEquals(true, ids.containsKey(codigo), codigo);
        }

        // La siembra de pruebas inserta usuarios con id fijo y no mueve la secuencia.
        jdbc.execute("SELECT setval(pg_get_serial_sequence('usuario','id'), (SELECT MAX(id) FROM usuario))");
        // Alta con dos roles: no hay lista blanca ni validación por nombre de rol.
        var creado = objectMapper.readTree(mockMvc.perform(post("/usuarios").header("Authorization", admin)
                        .contentType(APPLICATION_JSON).content("""
                                {"nombre":"Persona de prueba","email":"roles.alma@example.edu.co",
                                 "password":"Casilda2024!","idsRoles":[%d,%d]}
                                """.formatted(ids.get("ALMA_PSICOLOGIA"), ids.get("REVISOR"))))
                .andExpect(status().is2xxSuccessful())
                .andExpect(jsonPath("$.codigosRoles", org.hamcrest.Matchers.containsInAnyOrder(
                        "ALMA_PSICOLOGIA", "REVISOR")))
                .andReturn().getResponse().getContentAsString());
        long idUsuario = creado.path("id").asLong();
        mockMvc.perform(post("/auth/login").contentType(APPLICATION_JSON)
                        .content("{\"email\":\"roles.alma@example.edu.co\",\"password\":\"Casilda2024!\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.roles", org.hamcrest.Matchers.containsInAnyOrder(
                        "ALMA_PSICOLOGIA", "REVISOR")));

        // Edición: se reemplazan por los otros dos.
        mockMvc.perform(put("/usuarios/{id}", idUsuario).header("Authorization", admin)
                        .contentType(APPLICATION_JSON).content("""
                                {"nombre":"Persona de prueba","email":"roles.alma@example.edu.co",
                                 "idsRoles":[%d,%d]}
                                """.formatted(ids.get("ALMA_APH"), ids.get("ALMA_COORDINACION"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.codigosRoles", org.hamcrest.Matchers.containsInAnyOrder(
                        "ALMA_APH", "ALMA_COORDINACION")));
        mockMvc.perform(post("/auth/login").contentType(APPLICATION_JSON)
                        .content("{\"email\":\"roles.alma@example.edu.co\",\"password\":\"Casilda2024!\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.roles", org.hamcrest.Matchers.containsInAnyOrder(
                        "ALMA_APH", "ALMA_COORDINACION")));
        // Con el rol asignado desde la pantalla, la persona ya pasa los permisos de Línea Alma
        // (404 porque la atención no existe, no 403).
        mockMvc.perform(get("/alma/atenciones-aph/{id}", "ALMA-2099-999999")
                        .header("Authorization", bearer("roles.alma@example.edu.co")))
                .andExpect(status().isNotFound());
    }

    @Test
    void laPlantillaDeAsignacionNoHaceNadaSinReemplazarLaLista() throws Exception {
        aplicarRolesLineaAlma(dataSource);
        String plantilla = java.nio.file.Files.readString(
                java.nio.file.Path.of("database/plantilla_asignacion_roles_linea_alma.sql"));
        var error = org.junit.jupiter.api.Assertions.assertThrows(
                org.springframework.dao.DataAccessException.class, () -> jdbc.execute(plantilla));
        assertEquals(true, String.valueOf(error.getMostSpecificCause().getMessage()).contains("correos de ejemplo"));
    }

    @Test
    void laPlantillaDeAsignacionAgregaRolesPorCorreoYSePuedeRepetir() throws Exception {
        scriptsAnteriores();
        aplicarRolesLineaAlma(dataSource);
        String plantilla = java.nio.file.Files.readString(
                        java.nio.file.Path.of("database/plantilla_asignacion_roles_linea_alma.sql"))
                .replace("CORREO_APH_1@example.invalid", "USER@udea.edu.co")
                .replace("CORREO_PSICOLOGIA_1@example.invalid", "user@udea.edu.co")
                .replace("CORREO_COORDINACION_1@example.invalid", "gestor@udea.edu.co")
                .replace("CORREO_REVISOR_1@example.invalid", "gestor@udea.edu.co");
        String gestor = jdbc.queryForObject("SELECT email FROM usuario WHERE id=6", String.class);
        String preparada = plantilla.replace("gestor@udea.edu.co", gestor);
        Integer rolPrincipal = jdbc.queryForObject("SELECT idrol FROM usuario WHERE id=5", Integer.class);
        int rolesAntes = jdbc.queryForObject("SELECT count(*) FROM usuariorol WHERE idusuario=5", Integer.class);

        jdbc.execute(preparada);
        jdbc.execute(preparada);

        String asignados = """
                SELECT count(*) FROM usuariorol ur JOIN rol r ON r.id=ur.idrol
                WHERE ur.idusuario=? AND r.codigo=?
                """;
        assertEquals(1, jdbc.queryForObject(asignados, Integer.class, 5, "ALMA_APH"));
        assertEquals(1, jdbc.queryForObject(asignados, Integer.class, 5, "ALMA_PSICOLOGIA"));
        assertEquals(1, jdbc.queryForObject(asignados, Integer.class, 6, "ALMA_COORDINACION"));
        assertEquals(1, jdbc.queryForObject(asignados, Integer.class, 6, "REVISOR"));
        // No quita lo que la persona ya tenía ni cambia su rol principal.
        assertEquals(rolesAntes + 2,
                jdbc.queryForObject("SELECT count(*) FROM usuariorol WHERE idusuario=5", Integer.class));
        assertEquals(rolPrincipal, jdbc.queryForObject("SELECT idrol FROM usuario WHERE id=5", Integer.class));
        mockMvc.perform(get("/alma/bandeja/psicologia").header("Authorization", bearer("user@udea.edu.co")))
                .andExpect(status().isOk());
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
