package co.edu.udea.casilda.integration;

import com.fasterxml.jackson.databind.JsonNode;
import javax.sql.DataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.FileSystemResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.startsWith;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Ciclo del caso de Psicología: detalle, seguimientos, agenda, cierre, PDF y contención posterior. */
@Transactional
class CicloCasoPsicologiaIntegrationTest extends IntegrationTestBase {
    private static final String ATENCION = "ALMA-2092-000001";
    private static final String PRIMER_CONTACTO = """
            {"version":4,"consentimiento":{"otorgado":true,"medio":"VERBAL",
             "fechaRegistro":"2026-01-01T10:00:00Z","versionTexto":"ciclo-test"},
             "persona":{"primerNombre":"Persona","primerApellido":"De Prueba",
                        "correoPersonal":"persona.prueba@example.com"},
             "valoracionRiesgo":{"nivel":"MEDIO","descripcion":"Descripción clínica de prueba"},
             "dimensiones":["DIM_01"],"acuerdos":"Acuerdos clínicos de prueba",
             "proximoControl":"2099-12-01T10:00:00Z"}
            """;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private DataSource dataSource;

    @BeforeEach
    void preparar() {
        jdbc.execute("SELECT setval(pg_get_serial_sequence('endpoint','id'), (SELECT MAX(id) FROM endpoint))");
        new ResourceDatabasePopulator(
                new FileSystemResource("database/update_add_rol_tecnico_aph.sql"),
                new FileSystemResource("database/update_permisos_borrador_alma_aph.sql"),
                new FileSystemResource("database/update_permisos_derivacion_psicologia.sql"),
                new FileSystemResource("database/update_auditoria_recursos.sql"),
                new FileSystemResource("database/update_permisos_gestion_psicologia.sql"),
                new FileSystemResource("database/update_permisos_contencion_post_cierre.sql"),
                new FileSystemResource("database/migration_primer_contacto_psicologia.sql"),
                new FileSystemResource("database/insert_catalogos_primer_contacto_psicologia.sql"))
                .execute(dataSource);
        aplicarRolesLineaAlma(dataSource);
        ResourceDatabasePopulator ciclo = new ResourceDatabasePopulator(
                new FileSystemResource("database/update_ciclo_caso_psicologia.sql"));
        ciclo.execute(dataSource);
        ciclo.execute(dataSource);
        jdbc.update("""
                INSERT INTO catalogoalmaitem (catalogo,codigo,etiqueta,activo)
                VALUES ('textos-consentimiento','ciclo-test','Texto de prueba',true)
                ON CONFLICT (catalogo,codigo) DO UPDATE SET activo=true
                """);
        // Novedad ya tomada por profesional@udea.edu.co (id 3), que en estas pruebas tiene ALMA_PSICOLOGIA.
        jdbc.update("""
                INSERT INTO atencionalmaaph (codigo,version,estado,triaje,fechaderivacion,
                    consentimientomedio,consentimientofecha,consentimientoversion,
                    idusuariotomadorpsicologia,datos,fecha_creacion,fecha_actualizacion)
                VALUES (?,4,'PENDIENTE_PSICOLOGIA','MEDIO',now(),'VERBAL',now(),'ciclo-test',3,
                    '{"canalIngreso":"LLAMADA","motivoConsulta":"Motivo de prueba",
                      "persona":{"tipoIdentificacion":"CC","numeroIdentificacion":"1234509876"}}'::jsonb,
                    now(),now())
                """, ATENCION);
    }

    private String abrirCaso(String auth) throws Exception {
        return objectMapper.readTree(mockMvc.perform(
                        post("/alma/psicologia/novedades/{id}/primer-contacto", ATENCION)
                                .header("Authorization", auth).contentType(APPLICATION_JSON).content(PRIMER_CONTACTO))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString())
                .path("numeroCaso").asText();
    }

    private JsonNode caso(String numeroCaso, String auth) throws Exception {
        return objectMapper.readTree(mockMvc.perform(get("/alma/casos/{caso}", numeroCaso)
                        .header("Authorization", auth))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
    }

    private ResultActions seguimiento(String numeroCaso, String auth, String cuerpo) throws Exception {
        return mockMvc.perform(post("/alma/casos/{caso}/seguimientos", numeroCaso)
                .header("Authorization", auth).contentType(APPLICATION_JSON).content(cuerpo));
    }

    private ResultActions cierre(String numeroCaso, String auth, String cuerpo) throws Exception {
        return mockMvc.perform(post("/alma/casos/{caso}/cierre", numeroCaso)
                .header("Authorization", auth).contentType(APPLICATION_JSON).content(cuerpo));
    }

    @Test
    void detalleDelCasoRecienAbiertoYPermisosDeLectura() throws Exception {
        String psicologia = bearer("profesional@udea.edu.co");
        String numeroCaso = abrirCaso(psicologia);
        mockMvc.perform(get("/alma/casos/{caso}", numeroCaso).header("Authorization", psicologia))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.numeroCaso").value(numeroCaso))
                .andExpect(jsonPath("$.estado").value("ABIERTO"))
                .andExpect(jsonPath("$.persona.numeroIdentificacion").value("1234509876"))
                .andExpect(jsonPath("$.persona.correoPersonal").value("persona.prueba@example.com"))
                .andExpect(jsonPath("$.numeroSeguimientos").value(0))
                .andExpect(jsonPath("$.seguimientos", hasSize(0)))
                .andExpect(jsonPath("$.atenciones[0].idAtencion").value(ATENCION))
                .andExpect(jsonPath("$.notas[*].tipoOrigen", hasItem("PSICO")))
                .andExpect(jsonPath("$.primerContacto.autor").isNotEmpty())
                .andExpect(jsonPath("$.primerContacto.nota").doesNotExist())
                .andExpect(jsonPath("$.cierre").doesNotExist())
                .andExpect(jsonPath("$.pdfDisponible").value(false));
        for (String lector : new String[]{"admin@udea.edu.co", "revisor@udea.edu.co"}) {
            mockMvc.perform(get("/alma/casos/{caso}", numeroCaso).header("Authorization", bearer(lector)))
                    .andExpect(status().isOk());
        }
        mockMvc.perform(get("/alma/casos/{caso}", numeroCaso)
                        .header("Authorization", bearer("coordinador@udea.edu.co")))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.codigo").value("SIN_PERMISO"));
        mockMvc.perform(get("/alma/casos/{caso}", numeroCaso))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.codigo").value("NO_AUTENTICADO"));
        mockMvc.perform(get("/alma/casos/CAS-2000-999999").header("Authorization", psicologia))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.codigo").value("CASO_NO_ENCONTRADO"));
        mockMvc.perform(get("/alma/casos/{caso}/pdf", numeroCaso).header("Authorization", psicologia))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.codigo").value("PDF_NO_DISPONIBLE"));
    }

    @Test
    void seguimientosValidanYMuevenElCasoYLaAtencion() throws Exception {
        String psicologia = bearer("profesional@udea.edu.co");
        String numeroCaso = abrirCaso(psicologia);
        int version = caso(numeroCaso, psicologia).path("version").asInt();

        seguimiento(numeroCaso, bearer("revisor@udea.edu.co"), "{}")
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.codigo").value("SIN_PERMISO"));
        seguimiento(numeroCaso, psicologia, "{\"version\":" + version + ",")
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.codigo").value("VALIDACION"));
        seguimiento(numeroCaso, psicologia, """
                {"version":%d,"nota":"Seguimiento de prueba","valoracionRiesgo":"BAJO","deseaContinuar":false}
                """.formatted(version + 7))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("CONFLICTO_VERSION"))
                .andExpect(jsonPath("$.detalles.versionActual").value(version));
        seguimiento(numeroCaso, psicologia, """
                {"version":%d,"nota":"abc","deseaContinuar":true}
                """.formatted(version))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detalles.nota").exists())
                .andExpect(jsonPath("$.detalles.valoracionRiesgo").exists())
                .andExpect(jsonPath("$.detalles.proximoControl").exists());
        seguimiento(numeroCaso, psicologia, """
                {"version":%d,"nota":"%s","valoracionRiesgo":"BAJO","deseaContinuar":false}
                """.formatted(version, "x".repeat(3001)))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.detalles.nota").exists());

        // El primer contacto ya dejó su propio cambio de estado; se cuenta lo que agregan los seguimientos.
        String cambiosDeEstado = """
                SELECT count(*) FROM eventoatencionalma e JOIN atencionalmaaph a ON a.id=e.idatencion
                WHERE a.codigo=? AND e.accion='CAMBIO_ESTADO'
                """;
        int cambiosPrevios = jdbc.queryForObject(cambiosDeEstado, Integer.class, ATENCION);
        assertEquals("ABIERTO_ACTIVO",
                jdbc.queryForObject("SELECT estado FROM atencionalmaaph WHERE codigo=?", String.class, ATENCION));

        // Primer seguimiento: el servidor pasa la atención a EN_SEGUIMIENTO.
        seguimiento(numeroCaso, psicologia, """
                {"version":%d,"nota":"Primer seguimiento de prueba","valoracionRiesgo":"MEDIO",
                 "deseaContinuar":true,"proximoControl":"2099-12-16T04:30:00Z"}
                """.formatted(version))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.version").value(version + 1))
                .andExpect(jsonPath("$.estado").value("ACTIVO"))
                .andExpect(jsonPath("$.numeroSeguimientos").value(1))
                .andExpect(jsonPath("$.proximoControl").value("2099-12-16T04:30:00Z"))
                .andExpect(jsonPath("$.seguimientos[0].idSeguimiento", startsWith("SEG-")))
                .andExpect(jsonPath("$.seguimientos[0].numeroSeguimiento").value(1))
                .andExpect(jsonPath("$.seguimientos[0].recordatorio.estado").value("PENDIENTE"))
                .andExpect(jsonPath("$.seguimientos[0].recordatorio.correo").value("persona.prueba@example.com"))
                .andExpect(jsonPath("$.seguimientos[0].recordatorio.fechaEnvio").doesNotExist())
                .andExpect(jsonPath("$.atenciones[0].estado").value("EN_SEGUIMIENTO"))
                .andExpect(jsonPath("$.notas[*].tipoOrigen", hasItem("SEGTO")));
        assertEquals("EN_SEGUIMIENTO",
                jdbc.queryForObject("SELECT estado FROM atencionalmaaph WHERE codigo=?", String.class, ATENCION));
        assertEquals(cambiosPrevios + 1, jdbc.queryForObject(cambiosDeEstado, Integer.class, ATENCION));

        // Agenda: días de Bogotá y «hasta» inclusivo. Las 04:30Z del 16 son las 23:30 del 15 en Bogotá.
        mockMvc.perform(get("/alma/psicologia/agenda").header("Authorization", psicologia)
                        .param("desde", "2099-12-15").param("hasta", "2099-12-15"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].numeroCaso").value(numeroCaso))
                .andExpect(jsonPath("$[0].numeroSeguimientos").value(1))
                .andExpect(jsonPath("$[0].proximoControl").value("2099-12-16T04:30:00Z"));
        mockMvc.perform(get("/alma/psicologia/agenda").header("Authorization", psicologia)
                        .param("desde", "2099-12-16").param("hasta", "2099-12-16"))
                .andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(0)));
        mockMvc.perform(get("/alma/psicologia/agenda").header("Authorization", bearer("admin@udea.edu.co"))
                        .param("desde", "2099-12-15").param("hasta", "2099-12-15"))
                .andExpect(status().isOk()).andExpect(jsonPath("$[*].numeroCaso", not(hasItem(numeroCaso))));
        mockMvc.perform(get("/alma/psicologia/agenda").header("Authorization", bearer("revisor@udea.edu.co"))
                        .param("desde", "2099-12-15").param("hasta", "2099-12-15").param("alcance", "todos"))
                .andExpect(status().isOk()).andExpect(jsonPath("$[*].numeroCaso", hasItem(numeroCaso)));
        mockMvc.perform(get("/alma/psicologia/agenda").header("Authorization", psicologia)
                        .param("desde", "2099-12-16").param("hasta", "2099-12-15"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.detalles.desde").exists());
        mockMvc.perform(get("/alma/psicologia/agenda").header("Authorization", psicologia)
                        .param("alcance", "equipo"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.detalles.alcance").exists());
        mockMvc.perform(get("/alma/psicologia/agenda").header("Authorization", bearer("user@udea.edu.co")))
                .andExpect(status().isForbidden());

        // Segundo seguimiento sin continuidad: el caso queda en cierre, sin próximo control ni recordatorio.
        seguimiento(numeroCaso, psicologia, """
                {"version":%d,"nota":"La persona no desea continuar","valoracionRiesgo":"BAJO","deseaContinuar":false}
                """.formatted(version + 1))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.estado").value("EN_CIERRE"))
                .andExpect(jsonPath("$.numeroSeguimientos").value(2))
                .andExpect(jsonPath("$.proximoControl").doesNotExist())
                .andExpect(jsonPath("$.seguimientos[1].recordatorio").doesNotExist());
        // El segundo seguimiento no vuelve a cambiar el estado de la atención.
        assertEquals(cambiosPrevios + 1, jdbc.queryForObject(cambiosDeEstado, Integer.class, ATENCION));
        assertEquals(2, jdbc.queryForObject("""
                SELECT count(*) FROM eventocasopsicologia e JOIN casopsicologia c ON c.id=e.idcasopsicologia
                WHERE c.codigo=? AND e.accion='NOTA'
                """, Integer.class, numeroCaso));
    }

    @Test
    void cierreHeredaALasAtencionesHabilitaPdfYAdmiteContencionPosterior() throws Exception {
        String psicologia = bearer("profesional@udea.edu.co");
        String numeroCaso = abrirCaso(psicologia);
        int version = caso(numeroCaso, psicologia).path("version").asInt();

        mockMvc.perform(get("/alma/catalogos/motivos-cierre-psicologia").header("Authorization", psicologia))
                .andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(5)))
                .andExpect(jsonPath("$[*].codigo", hasItem("OTRO")));
        cierre(numeroCaso, bearer("revisor@udea.edu.co"), "{}").andExpect(status().isForbidden());
        cierre(numeroCaso, psicologia, "{\"version\":%d,\"motivo\":\"NO_EXISTE\"}".formatted(version))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.detalles.motivo").exists());
        cierre(numeroCaso, psicologia, "{\"version\":%d,\"motivo\":\"OTRO\",\"observacion\":\"corta\"}"
                .formatted(version))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.detalles.observacion").exists());
        cierre(numeroCaso, psicologia, "{\"version\":%d,\"motivo\":\"OBJETIVOS_CUMPLIDOS\"}".formatted(version + 7))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("CONFLICTO_VERSION"));
        cierre(numeroCaso, psicologia, """
                {"version":%d,"motivo":"OBJETIVOS_CUMPLIDOS","observacion":"Cierre acordado con la persona"}
                """.formatted(version))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("CERRADO"))
                .andExpect(jsonPath("$.version").value(version + 1))
                .andExpect(jsonPath("$.cierre.motivo").value("OBJETIVOS_CUMPLIDOS"))
                .andExpect(jsonPath("$.cierre.observacion").value("Cierre acordado con la persona"))
                .andExpect(jsonPath("$.cierre.autor").isNotEmpty())
                .andExpect(jsonPath("$.proximoControl").doesNotExist())
                .andExpect(jsonPath("$.pdfDisponible").value(true))
                .andExpect(jsonPath("$.atenciones[0].estado").value("CERRADO"));
        assertEquals(1, jdbc.queryForObject("""
                SELECT count(*) FROM atencionalmaaph
                WHERE codigo=? AND estado='CERRADO' AND datos->'cierre'->>'motivo'='OBJETIVOS_CUMPLIDOS'
                  AND datos->'cierre'->>'numeroCaso'=?
                """, Integer.class, ATENCION, numeroCaso));
        // El cierre heredado del caso no aparece en la bandeja como cierre por protocolo de intentos.
        mockMvc.perform(get("/alma/bandeja/psicologia").header("Authorization", psicologia)
                        .param("estado", "CERRADO"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.items[*].idAtencion", not(hasItem(ATENCION))));

        seguimiento(numeroCaso, psicologia, """
                {"version":%d,"nota":"Seguimiento tardío","valoracionRiesgo":"BAJO","deseaContinuar":false}
                """.formatted(version + 1))
                .andExpect(status().isUnprocessableEntity()).andExpect(jsonPath("$.codigo").value("CASO_CERRADO"));
        cierre(numeroCaso, psicologia, "{\"version\":%d,\"motivo\":\"OTRO\"}".formatted(version + 1))
                .andExpect(status().isUnprocessableEntity()).andExpect(jsonPath("$.codigo").value("CASO_CERRADO"));

        byte[] pdf = mockMvc.perform(get("/alma/casos/{caso}/pdf", numeroCaso)
                        .header("Authorization", bearer("revisor@udea.edu.co")))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", startsWith("application/pdf")))
                .andExpect(header().string("Content-Disposition", startsWith("attachment")))
                .andReturn().getResponse().getContentAsByteArray();
        assertTrue(pdf.length > 500);
        assertEquals("%PDF-", new String(pdf, 0, 5, java.nio.charset.StandardCharsets.US_ASCII));
        assertEquals(1, jdbc.queryForObject("""
                SELECT count(*) FROM eventocasopsicologia e JOIN casopsicologia c ON c.id=e.idcasopsicologia
                WHERE c.codigo=? AND e.accion='EXPORTACION'
                """, Integer.class, numeroCaso));

        // Contención posterior sobre el caso CAS- cerrado de la misma persona.
        mockMvc.perform(post("/alma/contenciones-post-cierre").header("Authorization", psicologia)
                        .contentType(APPLICATION_JSON).content(objectMapper.writeValueAsString(java.util.Map.of(
                                "idAtencion", ATENCION, "numeroCaso", numeroCaso,
                                "nota", "Contención posterior de prueba"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.numeroCaso").value(numeroCaso))
                .andExpect(jsonPath("$.tipoSeguimiento").value("POST_CIERRE"));
        mockMvc.perform(get("/alma/casos/{caso}", numeroCaso).header("Authorization", psicologia))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("CERRADO"))
                .andExpect(jsonPath("$.notas[*].tipoOrigen", hasItem("POST_CIERRE")));
    }
}
