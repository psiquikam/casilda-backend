package co.edu.udea.casilda.integration;

import org.junit.jupiter.api.Test;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.DriverManager;
import java.sql.SQLException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

@Testcontainers
class ControlMigracionesIntegrationTest {

    @Container
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine");

    @Test
    void creaRegistroRepetibleYExigeEvidenciaParaEstadosConfirmados() throws Exception {
        String script = Files.readString(Path.of("database/crear_control_migraciones.sql"));
        try (var connection = DriverManager.getConnection(
                POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
             var statement = connection.createStatement()) {
            statement.execute(script);
            statement.execute("""
                    INSERT INTO controlmigracion (identificador, descripcion, registrado_por)
                    VALUES ('pr31-version-1', 'Estados de cita', 'operador')
                    """);
            statement.execute(script);

            try (var result = statement.executeQuery(
                    "SELECT estado, fecha_aplicacion FROM controlmigracion WHERE identificador = 'pr31-version-1'")) {
                result.next();
                assertEquals("POR_VERIFICAR", result.getString("estado"));
                assertNull(result.getObject("fecha_aplicacion"));
            }

            assertThrows(SQLException.class, () -> statement.executeUpdate(
                    "UPDATE controlmigracion SET estado = 'APLICADA' WHERE identificador = 'pr31-version-1'"));
            assertThrows(SQLException.class, () -> statement.executeUpdate(
                    "UPDATE controlmigracion SET estado = 'NO_REQUERIDA' WHERE identificador = 'pr31-version-1'"));
            assertThrows(SQLException.class, () -> statement.executeUpdate(
                    "UPDATE controlmigracion SET sha256 = 'invalido' WHERE identificador = 'pr31-version-1'"));
            statement.executeUpdate("""
                    UPDATE controlmigracion
                    SET estado = 'APLICADA', fecha_verificacion = CURRENT_TIMESTAMP,
                        evidencia = 'Verificacion de esquema'
                    WHERE identificador = 'pr31-version-1'
                    """);
            statement.executeUpdate("""
                    INSERT INTO controlmigracion
                        (identificador, descripcion, estado, fecha_verificacion, evidencia, registrado_por)
                    VALUES ('pr39-sin-sql', 'Consentimiento APH', 'NO_REQUERIDA',
                            CURRENT_TIMESTAMP, 'Revision del PR y del esquema', 'operador')
                    """);
            assertThrows(SQLException.class, () -> statement.executeUpdate("""
                    INSERT INTO controlmigracion (identificador, descripcion, registrado_por)
                    VALUES ('pr31-version-1', 'Duplicado', 'operador')
                    """));
        }
    }
}
