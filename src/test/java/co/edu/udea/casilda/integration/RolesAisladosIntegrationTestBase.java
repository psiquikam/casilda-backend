package co.edu.udea.casilda.integration;

import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.SQLException;

import static org.junit.jupiter.api.Assertions.assertEquals;

abstract class RolesAisladosIntegrationTestBase extends IntegrationTestSupport {
    private static final PostgreSQLContainer<?> POSTGRES_ROLES =
            new PostgreSQLContainer<>("postgres:16-alpine")
                    .withDatabaseName("casilda")
                    .withUsername("test")
                    .withPassword("test");

    static {
        POSTGRES_ROLES.start();
    }

    @Autowired
    private DataSource rolesDataSource;

    @BeforeEach
    void verificarBaseDeDatosAislada() throws SQLException {
        try (Connection connection = rolesDataSource.getConnection()) {
            assertEquals(POSTGRES_ROLES.getJdbcUrl(), connection.getMetaData().getURL());
        }
    }

    @DynamicPropertySource
    static void registerDataSourceProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES_ROLES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES_ROLES::getUsername);
        registry.add("spring.datasource.password", POSTGRES_ROLES::getPassword);
    }
}
