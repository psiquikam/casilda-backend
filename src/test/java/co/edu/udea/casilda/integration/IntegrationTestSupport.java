package co.edu.udea.casilda.integration;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Sql(scripts = "/sql/integration-seed.sql", executionPhase = Sql.ExecutionPhase.BEFORE_TEST_METHOD)
abstract class IntegrationTestSupport {

    @Autowired
    protected MockMvc mockMvc;

    @Autowired
    protected ObjectMapper objectMapper;

    protected String login(final String email) throws Exception {
        String body = mockMvc.perform(
                        org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/auth/login")
                                .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                                .content("{\"email\":\"%s\",\"password\":\"Casilda2024!\"}".formatted(email)))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isOk())
                .andReturn().getResponse().getContentAsString();
        JsonNode json = objectMapper.readTree(body);
        return json.get("token").asText();
    }

    protected String bearer(final String email) throws Exception {
        return "Bearer " + login(email);
    }

    private javax.sql.DataSource fuenteRolesAlma;
    private java.util.List<String> rolesAlmaNuevos = java.util.List.of();

    /**
     * Deja el catálogo de roles y la matriz de permisos de Línea Alma como en un despliegue real
     * (database/update_roles_catalogo_linea_alma.sql) y le da a profesional@udea.edu.co el rol
     * ALMA_PSICOLOGIA sin quitarle PROFESIONAL. Llamar al final de la preparación de cada prueba,
     * después de los scripts de permisos anteriores. En pruebas sin transacción, lo creado se
     * retira al terminar para no afectar a otras clases.
     */
    protected void aplicarRolesLineaAlma(final javax.sql.DataSource dataSource) {
        org.springframework.jdbc.core.JdbcTemplate jdbc = new org.springframework.jdbc.core.JdbcTemplate(dataSource);
        java.util.List<String> antes = jdbc.queryForList("SELECT codigo FROM rol", String.class);
        new org.springframework.jdbc.datasource.init.ResourceDatabasePopulator(
                new org.springframework.core.io.FileSystemResource("database/update_roles_catalogo_linea_alma.sql"))
                .execute(dataSource);
        rolesAlmaNuevos = jdbc.queryForList("SELECT codigo FROM rol", String.class).stream()
                .filter(codigo -> !antes.contains(codigo)).toList();
        jdbc.update("""
                INSERT INTO usuariorol (idusuario, idrol)
                SELECT 3, r.id FROM rol r WHERE r.codigo = 'ALMA_PSICOLOGIA'
                  AND NOT EXISTS (SELECT 1 FROM usuariorol ur WHERE ur.idusuario = 3 AND ur.idrol = r.id)
                """);
        fuenteRolesAlma = dataSource;
    }

    @org.junit.jupiter.api.AfterEach
    void retirarRolesLineaAlma() {
        if (fuenteRolesAlma == null
                || org.springframework.transaction.support.TransactionSynchronizationManager.isActualTransactionActive()) {
            return;
        }
        org.springframework.jdbc.core.JdbcTemplate jdbc =
                new org.springframework.jdbc.core.JdbcTemplate(fuenteRolesAlma);
        jdbc.update("""
                DELETE FROM usuariorol WHERE idusuario = 3
                  AND idrol IN (SELECT id FROM rol WHERE codigo = 'ALMA_PSICOLOGIA')
                """);
        for (String codigo : rolesAlmaNuevos) {
            try {
                jdbc.update("DELETE FROM endpointrole WHERE idrol IN (SELECT id FROM rol WHERE codigo = ?)", codigo);
                jdbc.update("DELETE FROM usuariorol WHERE idrol IN (SELECT id FROM rol WHERE codigo = ?)", codigo);
                jdbc.update("DELETE FROM rol WHERE codigo = ?", codigo);
            } catch (org.springframework.dao.DataAccessException ex) {
                // Si la prueba dejó usuarios con ese rol, no se oculta su resultado con este error.
            }
        }
    }
}
