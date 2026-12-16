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

import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class CatalogoAlmaIntegrationTest extends IntegrationTestBase {
    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private DataSource dataSource;

    @Autowired
    private EntityManager entityManager;

    @BeforeEach
    void aislarCatalogos() {
        jdbcTemplate.update("DELETE FROM catalogoalmaitem");
    }

    @Test
    @Transactional
    void alineaCatalogosYPermiteMotivosNulosSinBorrarCodigosAnteriores() throws Exception {
        new ResourceDatabasePopulator(
                new FileSystemResource("database/insert_catalogos_aph.sql"),
                new FileSystemResource("database/update_rutas_linea_123_alma.sql")).execute(dataSource);
        jdbcTemplate.execute("ALTER TABLE derivacioninternaalma ALTER COLUMN motivo SET NOT NULL");
        jdbcTemplate.execute("ALTER TABLE rutaexternaalma ALTER COLUMN motivo SET NOT NULL");
        String migracion = Files.readString(Path.of("database/update_contrato_front_linea_alma.sql"))
                .replace("\nBEGIN;\n", "\n").replace("\nCOMMIT;", "\n");
        jdbcTemplate.execute(migracion);
        jdbcTemplate.execute(migracion);
        entityManager.clear();

        assertEquals(2, jdbcTemplate.queryForObject("""
                SELECT count(*) FROM information_schema.columns
                WHERE table_schema=current_schema() AND column_name='motivo' AND is_nullable='YES'
                  AND table_name IN ('derivacioninternaalma','rutaexternaalma')
                """, Integer.class));
        assertEquals(0, jdbcTemplate.queryForObject("""
                SELECT count(*) FROM catalogoalmaitem WHERE activo AND (
                    (catalogo='parentescos-solicitante' AND codigo IN
                     ('COMPANERIA_ACADEMICA','PERSONAL_ADMINISTRATIVO_UDEA','VECINA_VECINO',
                      'CONOCIDA_OTRO_VINCULO','SIN_VINCULO_PREVIO'))
                    OR (catalogo='destinos-internos' AND codigo='NO_ACEPTA_NO_DECIDE')
                    OR (catalogo='rutas-externas' AND codigo IN
                     ('NO_ACEPTA_NO_DECIDE','DUPLA_PSICOJURIDICA_SECRETARIA_MUJERES_MEDELLIN',
                      'GERENCIA_DIVERSIDADES_MEDELLIN','LINEA_122_FISCALIA','LINEA_155_NACIONAL','LINEA_123')))
                """, Integer.class));
        String auth = bearer("user@udea.edu.co");
        for (String[] catalogo : new String[][]{
                {"destinos-internos-aph", "3", "BIENESTAR_FACULTAD"},
                {"identidades-genero", "7", "MUJER_CIS"},
                {"vinculos-udea", "18", "ESTUDIANTE_PREGRADO"}}) {
            mockMvc.perform(get("/alma/catalogos/" + catalogo[0]).header("Authorization", auth))
                    .andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(Integer.parseInt(catalogo[1]))))
                    .andExpect(jsonPath("$[*].codigo", hasItem(catalogo[2])));
        }
        mockMvc.perform(get("/alma/catalogos/destinos-internos").header("Authorization", auth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.activo == true)].codigo", containsInAnyOrder(
                        "EA", "SPYB", "UAD", "PSICOORIENTACION_GENERO", "MASCULINIDADES",
                        "SIN_DECISION", "NO_APLICA")));
        mockMvc.perform(get("/alma/catalogos/rutas-externas").header("Authorization", auth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.activo == true)].codigo", containsInAnyOrder(
                        "CODIGO_FUCSIA", "COMISARIA_FAMILIA", "DEFENSORIA_PUEBLO", "DUPLA_PSICOJURIDICA",
                        "FISCALIA", "GERENCIA_DIVERSIDADES", "INSPECCION_POLICIA", "LINEA_123_AGENCIA_MUJER",
                        "LINEA_123_MUJER_ANTIOQUIA", "LINEA_122", "LINEA_155", "MODULO_DIVERSO_123",
                        "PROCURADURIA", "RUTA_SALUD", "OTRA", "SIN_DECISION")));
        mockMvc.perform(get("/alma/catalogos/parentescos-solicitante").header("Authorization", auth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.activo == true)].codigo", containsInAnyOrder(
                        "MADRE_PADRE", "HIJA_HIJO", "HERMANA_HERMANO", "OTRO_FAMILIAR", "PAREJA",
                        "EXPAREJA", "AMISTAD", "COMPANERIA_ESTUDIO", "COMPANERIA_TRABAJO", "DOCENTE",
                        "PERSONAL_ADMINISTRATIVO", "VECINDAD", "CONOCIDA", "SIN_VINCULO", "OTRO", "NO_INFORMA")));
    }

    @Test
    @Transactional
    void catalogosDePrimerContactoSonIdempotentesYRespetanCambiosAdministrativos() throws Exception {
        ResourceDatabasePopulator seed = new ResourceDatabasePopulator(
                new FileSystemResource("database/insert_catalogos_primer_contacto_psicologia.sql"));
        seed.execute(dataSource);
        seed.execute(dataSource);
        String auth = bearer("profesional@udea.edu.co");
        mockMvc.perform(get("/alma/catalogos/dimensiones-salud-mental"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/alma/catalogos/dimensiones-salud-mental").header("Authorization", auth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(15)))
                .andExpect(jsonPath("$[*].codigo", hasItem("DIM_01")))
                .andExpect(jsonPath("$[*].codigo", hasItem("DIM_15")));
        mockMvc.perform(get("/alma/catalogos/vinculos-agresor").header("Authorization", auth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(15)))
                .andExpect(jsonPath("$[*].codigo", hasItem("EXPAREJA")));

        jdbcTemplate.update("UPDATE catalogoalmaitem SET activo = false, etiqueta = 'Etiqueta configurada' "
                + "WHERE catalogo = 'dimensiones-salud-mental' AND codigo = 'DIM_01'");
        seed.execute(dataSource);
        entityManager.clear();
        mockMvc.perform(get("/alma/catalogos/dimensiones-salud-mental").header("Authorization", auth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.codigo == 'DIM_01')].activo", hasItem(false)))
                .andExpect(jsonPath("$[?(@.codigo == 'DIM_01')].etiqueta", hasItem("Etiqueta configurada")));
    }

    @Test
    @Transactional
    void informaItemsInactivosYPermiteRestaurarlosConElSeed() throws Exception {
        ResourceDatabasePopulator seed = new ResourceDatabasePopulator(
                new FileSystemResource("database/insert_catalogos_aph.sql"));
        seed.execute(dataSource);
        jdbcTemplate.update("UPDATE catalogoalmaitem SET activo = false WHERE catalogo = 'estratos' AND codigo = '1'");
        String auth = bearer("user@udea.edu.co");
        mockMvc.perform(get("/alma/catalogos/estratos").header("Authorization", auth))
                .andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(6)))
                .andExpect(jsonPath("$[?(@.codigo == '1')].activo", hasItem(false)));
        mockMvc.perform(get("/alma/catalogos/estratos").header("Authorization", "Bearer invalido"))
                .andExpect(status().isUnauthorized());
        seed.execute(dataSource);
        entityManager.clear();
        mockMvc.perform(get("/alma/catalogos/estratos").header("Authorization", auth))
                .andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(6)))
                .andExpect(jsonPath("$[?(@.codigo == '1')].activo", hasItem(true)));
    }

    @Test
    @Transactional
    void actualizaRutasLinea123DeFormaIdempotente() throws Exception {
        ResourceDatabasePopulator actualizacion = new ResourceDatabasePopulator(
                new FileSystemResource("database/update_rutas_linea_123_alma.sql"));
        actualizacion.execute(dataSource);
        actualizacion.execute(dataSource);

        assertEquals(3, jdbcTemplate.queryForObject("""
                SELECT count(*) FROM catalogoalmaitem WHERE catalogo='rutas-externas'
                  AND codigo IN ('LINEA_123_AGENCIA_MUJER','LINEA_123_MUJER_ANTIOQUIA','MODULO_DIVERSO_123')
                  AND activo
                """, Integer.class));
        mockMvc.perform(get("/alma/catalogos/rutas-externas").header("Authorization", bearer("user@udea.edu.co")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].codigo", hasItem("LINEA_123_AGENCIA_MUJER")))
                .andExpect(jsonPath("$[*].codigo", hasItem("LINEA_123_MUJER_ANTIOQUIA")))
                .andExpect(jsonPath("$[*].codigo", hasItem("MODULO_DIVERSO_123")));
    }

    @Test
    @Transactional
    void catalogosSonAutenticadosYElSeedActivaLosValoresConfigurados() throws Exception {
        ResourceDatabasePopulator seed = new ResourceDatabasePopulator(
                new FileSystemResource("database/insert_catalogos_aph.sql"));
        seed.execute(dataSource);
        seed.execute(dataSource);

        assertEquals(51, jdbcTemplate.queryForObject("SELECT count(*) FROM catalogoalmaitem", Integer.class));
        assertEquals(51, jdbcTemplate.queryForObject(
                "SELECT count(*) FROM catalogoalmaitem WHERE activo = true", Integer.class));

        mockMvc.perform(get("/alma/catalogos/estratos")).andExpect(status().isUnauthorized());
        String auth = bearer("user@udea.edu.co");
        mockMvc.perform(get("/alma/catalogos/estratos").header("Authorization", auth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(6)))
                .andExpect(jsonPath("$[*].codigo", hasItem("1")))
                .andExpect(jsonPath("$[*].activo", hasItem(true)));
        mockMvc.perform(get("/alma/catalogos/tipos-identificacion").header("Authorization", auth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.codigo == 'CC')].etiqueta", hasItem("Cédula")))
                .andExpect(jsonPath("$[?(@.codigo == 'CC')].activo", hasItem(true)));
        for (String catalogo : new String[]{"parentescos-solicitante", "destinos-internos",
                "rutas-externas", "resultados-ruta-externa", "motivos-cierre-aph"}) {
            mockMvc.perform(get("/alma/catalogos/" + catalogo).header("Authorization", auth))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$[*].activo", hasItem(true)));
        }
        mockMvc.perform(get("/alma/catalogos/textos-consentimiento").header("Authorization", auth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(0)));
        mockMvc.perform(get("/api-casilda/alma/catalogos/estratos")
                        .contextPath("/api-casilda").header("Authorization", auth))
                .andExpect(status().isOk());
        mockMvc.perform(get("/alma/catalogos/inexistente").header("Authorization", auth))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.codigo").value("CATALOGO_NO_ENCONTRADO"));
        mockMvc.perform(post("/alma/catalogos/estratos").header("Authorization", auth))
                .andExpect(status().isForbidden());

        jdbcTemplate.update("UPDATE catalogoalmaitem SET activo = false, etiqueta = 'Etiqueta obsoleta' "
                + "WHERE catalogo = 'estratos' AND codigo = '1'");
        seed.execute(dataSource);
        entityManager.clear();
        mockMvc.perform(get("/alma/catalogos/estratos").header("Authorization", auth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.codigo == '1')].etiqueta", hasItem("Estrato 1")))
                .andExpect(jsonPath("$[?(@.codigo == '1')].activo", hasItem(true)));
    }
}
