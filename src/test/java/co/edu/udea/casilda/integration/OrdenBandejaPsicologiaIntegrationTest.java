package co.edu.udea.casilda.integration;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.FileSystemResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.transaction.annotation.Transactional;

import javax.sql.DataSource;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Orden de la bandeja de Psicología (bandera ordenBandeja, pedidos BE-PR-01 y BE-PP-03). Las reglas son
 * las de casilda-frontend: psicologia/dominio/orden-bandeja.ts y orden-columna-bandeja.ts.
 */
@Transactional
class OrdenBandejaPsicologiaIntegrationTest extends IntegrationTestBase {
    /** Todas las filas de la prueba comparten este prefijo de documento para aislarlas de otras clases. */
    private static final String DOCUMENTO = "77700";
    private static final String A = "ALMA-2093-000001";
    private static final String B = "ALMA-2093-000002";
    private static final String C = "ALMA-2093-000003";
    private static final String D = "ALMA-2093-000004";
    private static final String E = "ALMA-2093-000010";
    private static final String CERRADA = "ALMA-2093-000005";

    @Autowired private JdbcTemplate jdbc;
    @Autowired private DataSource dataSource;
    private String psicologia;

    @BeforeEach
    void preparar() throws Exception {
        jdbc.execute("SELECT setval(pg_get_serial_sequence('endpoint','id'), (SELECT MAX(id) FROM endpoint))");
        new ResourceDatabasePopulator(
                new FileSystemResource("database/update_add_rol_tecnico_aph.sql"),
                new FileSystemResource("database/update_permisos_derivacion_psicologia.sql"),
                new FileSystemResource("database/update_permisos_gestion_psicologia.sql"),
                new FileSystemResource("database/migration_primer_contacto_psicologia.sql"))
                .execute(dataSource);
        aplicarRolesLineaAlma(dataSource);
        // En plazo: A vence en 11 h, E en 21 h, C en 22 h. Vencidas: B hace 2 h, D hace 18 h.
        novedad(A, "PENDIENTE_PSICOLOGIA", "ALTO", "WHATSAPP", 1, 3, "Álvaro", "Núñez", "1");
        novedad(B, "PENDIENTE_PSICOLOGIA", "BAJO", "LLAMADA", 50, null, "beatriz", "Zapata", "2");
        novedad(C, "PENDIENTE_PSICOLOGIA", "MEDIO", "REMISION_EA", 2, 1, "Carlos", "Nuñez", "3");
        novedad(D, "PENDIENTE_PSICOLOGIA", "ALTO", "REMISION_UAD", 30, null, "ana", "Ñandú", "4");
        novedad(E, "PENDIENTE_PSICOLOGIA", "MEDIO", "REMISION_SPYB", 3, null, "Ana", "Nuñez", "5");
        novedad(CERRADA, "CERRADO", "BAJO", "LLAMADA", 100, null, "Zoe", "Cerrada", "6");
        jdbc.update("""
                UPDATE atencionalmaaph SET datos = jsonb_set(datos, '{cierre}', '{"motivo":"NO_CONTACTO"}'::jsonb)
                WHERE codigo=?
                """, CERRADA);
        psicologia = bearer("profesional@udea.edu.co");
    }

    private void novedad(String codigo, String estado, String triaje, String canal, int horasDesdeDerivacion,
                         Integer tomadaPor, String nombre, String apellido, String sufijoDocumento) {
        jdbc.update("""
                INSERT INTO atencionalmaaph (codigo,version,estado,triaje,fechaderivacion,
                    consentimientomedio,consentimientofecha,consentimientoversion,
                    idusuariotomadorpsicologia,datos,fecha_creacion,fecha_actualizacion)
                VALUES (?,3,?,?,now() - (? * interval '1 hour'),'VERBAL',now(),'orden-test',?,
                    jsonb_build_object('canalIngreso', ?, 'motivoConsulta', 'Motivo de prueba',
                        'persona', jsonb_build_object('tipoIdentificacion','CC','numeroIdentificacion', ?,
                            'primerNombre', ?, 'primerApellido', ?)),
                    now(),now())
                """, codigo, estado, triaje, horasDesdeDerivacion, tomadaPor, canal,
                DOCUMENTO + sufijoDocumento, nombre, apellido);
    }

    private List<String> codigos(String... parametros) throws Exception {
        var peticion = get("/alma/bandeja/psicologia").header("Authorization", psicologia)
                .param("documento", DOCUMENTO).param("size", "50");
        boolean conEstado = false;
        for (int i = 0; i < parametros.length; i += 2) {
            peticion = peticion.param(parametros[i], parametros[i + 1]);
            conEstado |= parametros[i].equals("estado");
        }
        if (!conEstado) {
            // Es lo que envía la pantalla por defecto.
            peticion = peticion.param("estado", "PENDIENTE_PSICOLOGIA");
        }
        JsonNode respuesta = objectMapper.readTree(mockMvc.perform(peticion).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
        List<String> codigos = new ArrayList<>();
        respuesta.path("items").forEach(item -> codigos.add(item.path("idAtencion").asText()));
        return codigos;
    }

    @Test
    void sinSortVanPrimeroLasQueEstanEnPlazoYDespuesLasVencidas() throws Exception {
        // En plazo, de la más próxima a vencer a la menos próxima; vencidas, de la más reciente a la más antigua.
        assertEquals(List.of(A, E, C, B, D), codigos());
        // Sin estado (opción «Todos» de la pantalla) van pendientes y cerradas, con las cerradas al final.
        assertEquals(List.of(A, E, C, B, D, CERRADA), codigos("estado", ""));
        // Las cerradas por «No contacto» se piden con su estado y traen el motivo.
        assertEquals(List.of(CERRADA), codigos("estado", "CERRADO"));
        mockMvc.perform(get("/alma/bandeja/psicologia").header("Authorization", psicologia)
                        .param("documento", DOCUMENTO).param("estado", "CERRADO"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].motivoCierre").value("NO_CONTACTO"));
    }

    @Test
    void ordenaPorCadaColumnaConDesempatePorCodigo() throws Exception {
        // Persona: sin distinguir tildes ni mayúsculas, y la ñ después de la n.
        assertEquals(List.of(A, E, D, B, C), codigos("sort", "persona,asc"));
        assertEquals(List.of(C, B, D, E, A), codigos("sort", "persona,desc"));
        assertEquals(List.of(A, E, D, B, C), codigos("sort", "persona"));
        // Triaje por gravedad, no alfabético. «desc» invierte la columna, no el desempate por código.
        assertEquals(List.of(B, C, E, A, D), codigos("sort", "triaje,asc"));
        assertEquals(List.of(A, D, C, E, B), codigos("sort", "triaje,desc"));
        // Código en orden natural: 000002 va antes que 000010.
        assertEquals(List.of(A, B, C, D, E), codigos("sort", "codigo,asc"));
        assertEquals(List.of(E, D, C, B, A), codigos("sort", "codigo,desc"));
        // Canal por su etiqueta: Remisión de la Unidad…, Remisión de Seguridad…, Remisión del Equipo…,
        // Telefónico, WhatsApp.
        assertEquals(List.of(D, E, C, B, A), codigos("sort", "canal,asc"));
        assertEquals(List.of(A, B, C, E, D), codigos("sort", "canal,desc"));
        assertEquals(List.of(B, D, E, C, A), codigos("sort", "derivada,asc"));
        assertEquals(List.of(A, C, E, D, B), codigos("sort", "derivada,desc"));
        assertEquals(List.of(D, B, A, E, C), codigos("sort", "plazo,asc"));
        assertEquals(List.of(C, E, A, B, D), codigos("sort", "plazo,desc"));
        // A cargo: sin responsable va primero; después Admin (C) y Profesional (A).
        assertEquals(List.of(B, D, E, C, A), codigos("sort", "aCargo,asc"));
        assertEquals(List.of(A, C, B, D, E), codigos("sort", "aCargo,desc"));
        // Tipo y estado no distinguen entre novedades pendientes: queda el desempate por código.
        assertEquals(List.of(A, B, C, D, E), codigos("sort", "tipo,asc"));
        assertEquals(List.of(A, B, C, D, E), codigos("sort", "estado,desc"));
    }

    @Test
    void elOrdenSeAplicaAntesDePaginarYSeCombinaConLosFiltros() throws Exception {
        mockMvc.perform(get("/alma/bandeja/psicologia").header("Authorization", psicologia)
                        .param("documento", DOCUMENTO).param("sort", "persona,asc")
                        .param("estado", "PENDIENTE_PSICOLOGIA").param("size", "2").param("page", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(5))
                .andExpect(jsonPath("$.items.length()").value(2))
                .andExpect(jsonPath("$.items[0].idAtencion").value(D))
                .andExpect(jsonPath("$.items[1].idAtencion").value(B));
        assertEquals(List.of(E, C), codigos("sort", "persona,asc", "triaje", "MEDIO"));
        assertEquals(List.of(D, B), codigos("sort", "plazo,asc", "semaforo", "ROJO"));
    }

    @Test
    void rechazaUnSortQueNoSeEntiende() throws Exception {
        for (String sort : new String[]{"inventada,asc", "persona,arriba", "persona,asc,otra", ",asc"}) {
            mockMvc.perform(get("/alma/bandeja/psicologia").header("Authorization", psicologia)
                            .param("sort", sort))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.codigo").value("VALIDACION"))
                    .andExpect(jsonPath("$.detalles.sort").exists());
        }
    }
}
