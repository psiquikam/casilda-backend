package co.edu.udea.casilda.integration;

import javax.sql.DataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.FileSystemResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.test.context.TestPropertySource;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// La consulta previa viene encendida por defecto; esta clase comprueba el apagado por configuración.
@TestPropertySource(properties = "app.alma.consulta-previa.habilitada=false")
class ConsultaPreviaAlmaDeshabilitadaIntegrationTest extends IntegrationTestBase {
    @Autowired private JdbcTemplate jdbc;
    @Autowired private DataSource dataSource;

    @BeforeEach
    void preparar() {
        jdbc.execute("SELECT setval(pg_get_serial_sequence('endpoint', 'id'), (SELECT MAX(id) FROM endpoint))");
        new ResourceDatabasePopulator(
                new FileSystemResource("database/update_auditoria_recursos.sql"),
                new FileSystemResource("database/update_historial_auditoria_aph.sql"),
                new FileSystemResource("database/update_consulta_previa_aph.sql"))
                .execute(dataSource);
    }

    @Test
    void endpointNoEstaDisponibleSiSeApagaInclusoConPermisos() throws Exception {
        mockMvc.perform(get("/alma/personas/consulta").header("Authorization", bearer("admin@udea.edu.co"))
                        .param("tipoIdentificacion", "CC").param("numeroIdentificacion", "100000001"))
                .andExpect(status().isNotFound());
    }

    @Test
    void laAuditoriaSigueDisponibleAunqueSeApagueLaConsultaPrevia() throws Exception {
        mockMvc.perform(get("/alma/auditoria").header("Authorization", bearer("admin@udea.edu.co")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("VALIDACION"))
                .andExpect(jsonPath("$.detalles.tipoContexto").exists());
    }
}
