package co.edu.udea.casilda.integration;

import co.edu.udea.casilda.service.ReglasFase3Alma;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import jakarta.persistence.EntityManager;
import java.util.function.Consumer;
import javax.sql.DataSource;
import org.junit.jupiter.api.AfterEach;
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
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Fase 3 de Línea Alma: catálogos con grupo y padre, diagnósticos, caracterización ampliada,
 * violencias, evaluación, contacto efectivo, reserva del caso, controles con registro, remisiones
 * con origen y controles en la bandeja.
 */
@Transactional
class Fase3FormularioVioletaIntegrationTest extends IntegrationTestBase {
    private static final String ATENCION = "ALMA-2094-000001";
    private static final String DOCUMENTO = "7780000001";
    private static final String CONSENTIMIENTO = """
            {"otorgado":true,"medio":"VERBAL","fechaRegistro":"2026-01-01T10:00:00Z","versionTexto":"f3-test"}
            """;
    private static final String PRIMER_CONTACTO = """
            {"version":4,"consentimiento":%s,
             "persona":{"primerNombre":"Persona","primerApellido":"De Prueba"},
             "valoracionRiesgo":{"nivel":"MEDIO","descripcion":"Descripción clínica de prueba"},
             "dimensiones":["DIM_01"],"acuerdos":"Acuerdos clínicos de prueba",
             "proximoControl":"2099-12-01T10:00:00Z"}
            """.formatted(CONSENTIMIENTO);
    @Autowired private JdbcTemplate jdbc;
    @Autowired private DataSource dataSource;
    @Autowired private EntityManager em;
    @Autowired private ReglasFase3Alma reglas;
    private String psicologia;
    private String admin;

    @BeforeEach
    void preparar() throws Exception {
        jdbc.execute("SELECT setval(pg_get_serial_sequence('endpoint','id'), (SELECT MAX(id) FROM endpoint))");
        new ResourceDatabasePopulator(
                new FileSystemResource("database/update_add_rol_tecnico_aph.sql"),
                new FileSystemResource("database/update_permisos_borrador_alma_aph.sql"),
                new FileSystemResource("database/update_permisos_derivacion_psicologia.sql"),
                new FileSystemResource("database/update_auditoria_recursos.sql"),
                new FileSystemResource("database/update_permisos_gestion_psicologia.sql"),
                new FileSystemResource("database/migration_primer_contacto_psicologia.sql"),
                new FileSystemResource("database/insert_catalogos_aph.sql"),
                new FileSystemResource("database/insert_catalogos_primer_contacto_psicologia.sql"))
                .execute(dataSource);
        aplicarRolesLineaAlma(dataSource);
        // El script de la fase 3 corre dos veces: debe poder repetirse.
        ResourceDatabasePopulator fase3 = new ResourceDatabasePopulator(
                new FileSystemResource("database/update_ciclo_caso_psicologia.sql"),
                new FileSystemResource("database/update_fase3_formulario_violeta.sql"));
        fase3.execute(dataSource);
        fase3.execute(dataSource);
        jdbc.update("""
                INSERT INTO catalogoalmaitem (catalogo,codigo,etiqueta,activo) VALUES
                    ('textos-consentimiento','f3-test','Texto de prueba',true),
                    ('resultados-intento','NO_CONTESTA','No contesta',true)
                ON CONFLICT (catalogo,codigo) DO UPDATE SET activo=true
                """);
        novedad(ATENCION, DOCUMENTO);
        psicologia = bearer("profesional@udea.edu.co");
        admin = bearer("admin@udea.edu.co");
    }

    @AfterEach
    void apagarReglas() {
        reglas.setContactoEfectivo(false);
        reglas.setControlesVioleta(false);
        reglas.setSeguimientosEnBandeja(false);
    }

    /** Novedad ya tomada por profesional@udea.edu.co (id 3), que en estas pruebas tiene ALMA_PSICOLOGIA. */
    private void novedad(String codigo, String documento) {
        jdbc.update("""
                INSERT INTO atencionalmaaph (codigo,version,estado,triaje,fechaderivacion,
                    consentimientomedio,consentimientofecha,consentimientoversion,
                    idusuariotomadorpsicologia,datos,fecha_creacion,fecha_actualizacion)
                VALUES (?,4,'PENDIENTE_PSICOLOGIA','MEDIO',now(),'VERBAL',now(),'f3-test',3,
                    jsonb_build_object('canalIngreso','LLAMADA','motivoConsulta','Motivo de prueba',
                        'persona', jsonb_build_object('tipoIdentificacion','CC','numeroIdentificacion', ?)),
                    now(),now())
                """, codigo, documento);
    }

    private ObjectNode primerContacto(Consumer<ObjectNode> cambios) throws Exception {
        ObjectNode cuerpo = (ObjectNode) objectMapper.readTree(PRIMER_CONTACTO);
        cambios.accept(cuerpo);
        return cuerpo;
    }

    private ResultActions enviar(String ruta, String auth, Object cuerpo) throws Exception {
        return mockMvc.perform(post(ruta).header("Authorization", auth).contentType(APPLICATION_JSON)
                .content(cuerpo instanceof String texto ? texto : objectMapper.writeValueAsString(cuerpo)));
    }

    private ResultActions registrarPrimerContacto(ObjectNode cuerpo) throws Exception {
        return enviar("/alma/psicologia/novedades/" + ATENCION + "/primer-contacto", psicologia, cuerpo);
    }

    private JsonNode leer(String ruta, String auth) throws Exception {
        em.flush();
        return objectMapper.readTree(mockMvc.perform(get(ruta).header("Authorization", auth))
                .andExpect(status().isOk()).andReturn().getResponse()
                .getContentAsString(java.nio.charset.StandardCharsets.UTF_8));
    }

    private String abrirCaso() throws Exception {
        int version = leer("/alma/psicologia/novedades/" + ATENCION, psicologia).path("version").asInt();
        return objectMapper.readTree(registrarPrimerContacto(primerContacto(c -> c.put("version", version)))
                        .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString())
                .path("numeroCaso").asText();
    }

    private ObjectNode json(String texto) throws Exception {
        return (ObjectNode) objectMapper.readTree(texto);
    }

    @Test
    void catalogosTraenGrupoYPadreYLosDiagnosticosSeBuscan() throws Exception {
        mockMvc.perform(get("/alma/catalogos/destinos-internos").header("Authorization", psicologia))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.codigo=='TELEPSIQUIATRIA')].grupo", hasItem("CONVENIO_BIENESTAR")))
                // Los destinos de siempre no traen la clave.
                .andExpect(jsonPath("$[?(@.codigo=='SPYB')].grupo", hasSize(0)));
        mockMvc.perform(get("/alma/catalogos/municipios").header("Authorization", psicologia))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.codigo=='05001')].padre", hasItem("05")));
        mockMvc.perform(get("/alma/catalogos/subtipos-violencia").header("Authorization", psicologia))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.codigo=='TEC_CIBERACOSO')].grupo", hasItem("NUEVAS_TECNOLOGIAS")))
                .andExpect(jsonPath("$[?(@.codigo=='TEC_CIBERACOSO')].padre", hasItem("PSICOLOGICA")));
        for (String catalogo : new String[]{"sexos", "orientaciones-sexuales", "estados-civiles", "escolaridades",
                "regimenes-salud", "eps", "departamentos", "sedes", "unidades-academicas", "programas",
                "discapacidades", "tipos-violencia", "ambitos-hecho", "lugares-ocurrencia",
                "actividades-misionales", "vinculos-agresor-udea", "tipos-diagnostico"}) {
            mockMvc.perform(get("/alma/catalogos/{c}", catalogo).header("Authorization", psicologia))
                    .andExpect(status().isOk()).andExpect(jsonPath("$[0].codigo").isNotEmpty());
        }

        mockMvc.perform(get("/alma/diagnosticos").param("q", "ANSIEDAD").header("Authorization", psicologia))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].codigo").value("F411"))
                .andExpect(jsonPath("$[0].nombre").value("Trastorno de ansiedad generalizada"));
        mockMvc.perform(get("/alma/diagnosticos").param("q", "f3").header("Authorization", psicologia))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].codigo").value("F320"));
        mockMvc.perform(get("/alma/diagnosticos").param("q", "problemas").param("limite", "2")
                        .header("Authorization", psicologia))
                .andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(2)));
        mockMvc.perform(get("/alma/diagnosticos").param("q", "z").header("Authorization", psicologia))
                .andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(0)));
        // Lectura para quien lee Psicología; los demás roles no entran.
        mockMvc.perform(get("/alma/diagnosticos").param("q", "ansiedad")
                        .header("Authorization", bearer("revisor@udea.edu.co")))
                .andExpect(status().isOk());
        mockMvc.perform(get("/alma/diagnosticos").param("q", "ansiedad")
                        .header("Authorization", bearer("coordinador@udea.edu.co")))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.codigo").value("SIN_PERMISO"));
    }

    @Test
    void rutaExternaConEntidadOtraYRemisionYaAbierta() throws Exception {
        ObjectNode ruta = json("""
                {"tipoContexto":"ATENCION_APH","idContexto":"%s","entidad":"OTRA",
                 "motivo":"Motivo de la remisión","fechaActivacion":"2026-12-01","perfilOrigen":"APH",
                 "numeroControl":1}
                """.formatted(ATENCION));
        enviar("/alma/rutas-externas", psicologia, ruta.deepCopy().put("entidadOtra", "ab"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.detalles.entidadOtra").exists());
        String otraEntidad = jdbc.queryForObject("""
                SELECT codigo FROM catalogoalmaitem WHERE catalogo='rutas-externas' AND activo
                  AND codigo <> 'OTRA' ORDER BY id LIMIT 1
                """, String.class);
        enviar("/alma/rutas-externas", psicologia,
                ruta.deepCopy().put("entidad", otraEntidad).put("entidadOtra", "Comisaría de familia"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.detalles.entidadOtra").exists());
        enviar("/alma/rutas-externas", psicologia, ruta.deepCopy().put("perfilOrigen", "OTRO"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.detalles.perfilOrigen").exists());

        // Psicología siempre queda como PSICOLOGIA, aunque llegue otro perfil.
        String idRuta = objectMapper.readTree(enviar("/alma/rutas-externas", psicologia,
                        ruta.deepCopy().put("entidadOtra", "Comisaría de familia"))
                .andExpect(status().is2xxSuccessful())
                .andExpect(jsonPath("$.entidadOtra").value("Comisaría de familia"))
                .andExpect(jsonPath("$.perfilOrigen").value("PSICOLOGIA"))
                .andExpect(jsonPath("$.numeroControl").value(1))
                .andExpect(jsonPath("$.autor").isNotEmpty())
                .andReturn().getResponse().getContentAsString()).path("idRuta").asText();

        // Sin la regla, repetir el destino sigue permitido.
        enviar("/alma/rutas-externas", psicologia, ruta.deepCopy().put("entidadOtra", "Comisaría de familia"))
                .andExpect(status().is2xxSuccessful());
        reglas.setControlesVioleta(true);
        enviar("/alma/rutas-externas", psicologia, ruta.deepCopy().put("entidadOtra", "  comisaría  de FAMILIA "))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("REMISION_YA_ABIERTA"))
                .andExpect(jsonPath("$.detalles.idRemision").value(idRuta))
                .andExpect(jsonPath("$.detalles.perfilOrigen").value("PSICOLOGIA"));
        // Otra entidad «Otra» distinta sí se puede abrir.
        enviar("/alma/rutas-externas", psicologia, ruta.deepCopy().put("entidadOtra", "Casa de justicia"))
                .andExpect(status().is2xxSuccessful());

        ObjectNode interna = json("""
                {"tipoContexto":"ATENCION_APH","idContexto":"%s","destino":"TELEPSIQUIATRIA",
                 "motivo":"Motivo de la remisión"}
                """.formatted(ATENCION));
        enviar("/alma/derivaciones/internas", admin, interna.deepCopy().put("perfilOrigen", "APH"))
                .andExpect(status().is2xxSuccessful()).andExpect(jsonPath("$.perfilOrigen").value("APH"));
        enviar("/alma/derivaciones/internas", psicologia, interna)
                .andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("REMISION_YA_ABIERTA"))
                .andExpect(jsonPath("$.detalles.perfilOrigen").value("APH"));

        // Con la regla del contacto efectivo, Psicología no remite hasta que la atención inicia. ADMIN como APH sí.
        reglas.setContactoEfectivo(true);
        enviar("/alma/derivaciones/internas", psicologia, interna.deepCopy().put("destino", "REMISION_HAMA"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.codigo").value("ATENCION_NO_INICIADA"));
        enviar("/alma/derivaciones/internas", admin,
                interna.deepCopy().put("destino", "REMISION_HAMA").put("perfilOrigen", "APH"))
                .andExpect(status().is2xxSuccessful());
    }

    @Test
    void primerContactoConCaracterizacionViolenciasYEvaluacion() throws Exception {
        ObjectNode completo = primerContacto(c -> {
            ObjectNode persona = (ObjectNode) c.get("persona");
            persona.put("departamento", "05").put("municipio", "05001").put("direccion", "Calle 1 # 2-3")
                    .put("barrio", "Centro").put("sexo", "MUJER").put("telefonoAdicional", "3001234567")
                    .put("unidadAcademica", "UA_DEMO_1").put("programa", "PRG_DEMO_11")
                    .put("discapacidadOtra", "Otra condición");
            persona.putArray("discapacidades").add("OTRA").add("BAJA_VISION");
            c.put("relacionadaConViolencias", true);
            ObjectNode tipo = c.putArray("tipologiaViolencias").addObject().put("tipo", "PSICOLOGICA");
            tipo.putArray("subtipos").add("HUMILLACION").add("TEC_CIBERACOSO");
            c.putObject("contextoHechos").put("ambito", "VIRTUAL").put("lugar", "ENTORNO_VIRTUAL")
                    .put("enActividadMisional", true).put("actividadMisional", "DOCENCIA");
            c.putObject("presuntoAgresor").put("primerNombre", "Juan").put("segundoNombre", "Carlos")
                    .put("primerApellido", "Pérez").put("vinculo", "OTRO").put("vinculoOtro", "Vecino")
                    .put("vinculoUdea", "ESTUDIANTE").put("convivencia", false);
            c.putObject("evaluacion").put("antecedentes", "Antecedentes relevantes del caso")
                    .put("diagnosticoPrincipal", "F411").put("tipoDiagnostico", "EN_ESTUDIO");
        });

        rechaza(completo, c -> ((ObjectNode) c.get("persona")).put("municipio", "17001"), "persona.municipio");
        rechaza(completo, c -> ((ObjectNode) c.get("persona")).put("programa", "PRG_DEMO_21"), "persona.programa");
        rechaza(completo, c -> ((ObjectNode) c.get("persona")).put("sexo", "INVENTADO"), "persona.sexo");
        rechaza(completo, c -> ((ObjectNode) c.get("persona")).put("telefonoAdicional", "abc"),
                "persona.telefonoAdicional");
        rechaza(completo, c -> ((ObjectNode) c.get("persona")).putArray("discapacidades")
                .add("SIN_DISCAPACIDAD").add("CIEGA"), "persona.discapacidades");
        rechaza(completo, c -> ((ObjectNode) c.get("persona")).remove("discapacidadOtra"),
                "persona.discapacidadOtra");
        rechaza(completo, c -> ((ObjectNode) c.get("persona")).put("vinculoUniversidad", "EXTERNO"),
                "persona.programa");
        rechaza(completo, c -> ((ObjectNode) c.get("persona")).put("campoInventado", "x"), "persona.campoInventado");
        rechaza(completo, c -> c.remove("relacionadaConViolencias"), "relacionadaConViolencias");
        rechaza(completo, c -> c.put("relacionadaConViolencias", false), "tipologiaViolencias");
        rechaza(completo, c -> c.putArray("tipologiaViolencias"), "tipologiaViolencias");
        rechaza(completo, c -> ((ObjectNode) c.get("tipologiaViolencias").get(0)).put("tipo", "SEXUAL"),
                "tipologiaViolencias");
        rechaza(completo, c -> ((ObjectNode) c.get("tipologiaViolencias").get(0)).putArray("subtipos")
                .add("NO_APLICA").add("HUMILLACION"), "tipologiaViolencias");
        rechaza(completo, c -> ((ObjectNode) c.get("contextoHechos")).remove("actividadMisional"),
                "contextoHechos.actividadMisional");
        rechaza(completo, c -> ((ObjectNode) c.get("contextoHechos")).put("ambito", "INVENTADO"),
                "contextoHechos.ambito");
        rechaza(completo, c -> ((ObjectNode) c.get("presuntoAgresor")).put("nombres", "Juan Carlos"),
                "presuntoAgresor");
        rechaza(completo, c -> ((ObjectNode) c.get("presuntoAgresor")).remove("vinculoOtro"),
                "presuntoAgresor.vinculoOtro");
        rechaza(completo, c -> ((ObjectNode) c.get("presuntoAgresor")).put("vinculoUdea", "INVENTADO"),
                "presuntoAgresor.vinculoUdea");
        rechaza(completo, c -> ((ObjectNode) c.get("evaluacion")).remove("tipoDiagnostico"),
                "evaluacion.tipoDiagnostico");
        rechaza(completo, c -> ((ObjectNode) c.get("evaluacion")).put("diagnosticoPrincipal", "X999"),
                "evaluacion.diagnosticoPrincipal");
        rechaza(completo, c -> ((ObjectNode) c.get("evaluacion")).put("analisis", "corto"), "evaluacion.analisis");

        String numeroCaso = objectMapper.readTree(registrarPrimerContacto(completo)
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString())
                .path("numeroCaso").asText();

        JsonNode caso = leer("/alma/casos/" + numeroCaso, psicologia);
        assertEquals("05001", caso.path("persona").path("municipio").asText());
        assertEquals("OTRA", caso.path("persona").path("discapacidades").path(0).asText());
        JsonNode primero = caso.path("primerContacto");
        assertEquals(true, primero.path("relacionadaConViolencias").asBoolean());
        assertEquals("TEC_CIBERACOSO", primero.path("tipologiaViolencias").path(0).path("subtipos").path(1).asText());
        assertEquals("DOCENCIA", primero.path("contextoHechos").path("actividadMisional").asText());
        assertEquals("Juan", primero.path("presuntoAgresor").path("primerNombre").asText());
        assertEquals("Juan Carlos", primero.path("presuntoAgresor").path("nombres").asText());
        assertEquals("Pérez", primero.path("presuntoAgresor").path("apellidos").asText());
        assertEquals("Vecino", caso.path("presuntoAgresor").path("vinculoOtro").asText());
        assertEquals("Trastorno de ansiedad generalizada", primero.path("diagnosticoPrincipalNombre").asText());
        // Se guarda en cuatro campos, sin «nombres» ni «apellidos».
        assertEquals(0, jdbc.queryForObject("""
                SELECT count(*) FROM primercontactopsicologia
                WHERE datos->'presuntoAgresor' ? 'nombres' OR datos->'presuntoAgresor' ? 'apellidos'
                """, Integer.class));

        // La caracterización ampliada es de Psicología: no vuelve en la atención que lee APH.
        JsonNode atencion = leer("/alma/atenciones-aph/" + ATENCION, admin);
        assertEquals("Persona", atencion.path("persona").path("primerNombre").asText());
        for (String campo : new String[]{"municipio", "departamento", "sexo", "discapacidades", "direccion"}) {
            assertEquals(false, atencion.path("persona").has(campo), campo);
        }
        assertEquals(false, atencion.has("psicologia"));
        assertEquals("05001", leer("/alma/psicologia/novedades/" + ATENCION, psicologia)
                .path("persona").path("municipio").asText());
    }

    private void rechaza(ObjectNode base, Consumer<ObjectNode> cambio, String campo) throws Exception {
        ObjectNode cuerpo = base.deepCopy();
        cambio.accept(cuerpo);
        registrarPrimerContacto(cuerpo).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("VALIDACION"))
                .andExpect(jsonPath("$.detalles['" + campo + "']").exists());
    }

    @Test
    void elPrimerContactoDeSiempreSigueIgualYParteElNombreDelAgresor() throws Exception {
        ObjectNode cuerpo = primerContacto(c -> c.putObject("presuntoAgresor")
                .put("nombres", "Ana María").put("apellidos", "Ruiz").put("vinculo", "OTRO"));
        String numeroCaso = objectMapper.readTree(registrarPrimerContacto(cuerpo)
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString())
                .path("numeroCaso").asText();
        JsonNode agresor = leer("/alma/casos/" + numeroCaso, psicologia).path("presuntoAgresor");
        assertEquals("Ana", agresor.path("primerNombre").asText());
        assertEquals("María", agresor.path("segundoNombre").asText());
        assertEquals("Ruiz", agresor.path("primerApellido").asText());
        assertEquals("Ana María", agresor.path("nombres").asText());
        assertEquals("Ruiz", agresor.path("apellidos").asText());
    }

    @Test
    void elScriptParteElPresuntoAgresorYaGuardado() throws Exception {
        abrirCaso();
        em.flush();
        Long atencion = jdbc.queryForObject("SELECT id FROM atencionalmaaph WHERE codigo=?", Long.class, ATENCION);
        // Un primer contacto guardado antes de la fase 3: nombres y apellidos unidos.
        jdbc.update("""
                UPDATE primercontactopsicologia
                SET datos = jsonb_set(datos, '{presuntoAgresor}',
                    '{"nombres":" Ana María  del Pilar ","apellidos":"Ruiz","vinculo":"OTRO"}'::jsonb)
                WHERE idatencion=?
                """, atencion);
        ResourceDatabasePopulator fase3 = new ResourceDatabasePopulator(
                new FileSystemResource("database/update_fase3_formulario_violeta.sql"));
        fase3.execute(dataSource);
        fase3.execute(dataSource);
        JsonNode agresor = jdbc.queryForObject("""
                SELECT datos->'presuntoAgresor' FROM primercontactopsicologia WHERE idatencion=?
                """, (rs, fila) -> {
            try {
                return objectMapper.readTree(rs.getString(1));
            } catch (Exception ex) {
                throw new IllegalStateException(ex);
            }
        }, atencion);
        assertEquals("Ana", agresor.path("primerNombre").asText());
        assertEquals("María  del Pilar", agresor.path("segundoNombre").asText());
        assertEquals("Ruiz", agresor.path("primerApellido").asText());
        assertEquals(false, agresor.has("segundoApellido"));
        assertEquals(false, agresor.has("nombres"));
        assertEquals("OTRO", agresor.path("vinculo").asText());
        // Permisos de las rutas nuevas: operan ADMIN y ALMA_PSICOLOGIA; leen además coordinación y revisor.
        assertEquals(4, permisos("/alma/diagnosticos", "GET"));
        assertEquals(2, permisos("/alma/psicologia/novedades/{idAtencion}/iniciar-atencion", "POST"));
        assertEquals(2, permisos("/alma/psicologia/novedades/{idAtencion}/reserva-caso", "POST"));
        assertEquals(2, permisos("/alma/casos/{numeroCaso}/control/tomar", "POST"));
    }

    private int permisos(String ruta, String metodo) {
        return jdbc.queryForObject("""
                SELECT count(*) FROM endpointrole er JOIN endpoint e ON e.id = er.idendpoint
                WHERE e.path = ? AND e.http_method = ?
                """, Integer.class, ruta, metodo);
    }

    @Test
    void psicologiaEditaLaCaracterizacionAmpliadaDeLaPersona() throws Exception {
        String ruta = "/alma/psicologia/novedades/" + ATENCION + "/persona";
        mockMvc.perform(patch(ruta).header("Authorization", psicologia).contentType(APPLICATION_JSON)
                        .content("""
                                {"version":4,"persona":{"departamento":"05","municipio":"05001",
                                 "telefonoAdicional":"3001234567","discapacidades":["CIEGA"]}}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.persona.municipio").value("05001"))
                .andExpect(jsonPath("$.persona.discapacidades[0]").value("CIEGA"))
                .andExpect(jsonPath("$.version").value(5));
        // El municipio se comprueba contra el departamento ya guardado.
        mockMvc.perform(patch(ruta).header("Authorization", psicologia).contentType(APPLICATION_JSON)
                        .content("{\"version\":5,\"persona\":{\"municipio\":\"17001\"}}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detalles['persona.municipio']").exists());
        mockMvc.perform(patch(ruta).header("Authorization", psicologia).contentType(APPLICATION_JSON)
                        .content("{\"version\":5,\"persona\":{\"vinculoUniversidad\":\"EXTERNO\",\"sede\":\"OTRA\"}}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detalles['persona.sede']").exists());
        mockMvc.perform(patch(ruta).header("Authorization", psicologia).contentType(APPLICATION_JSON)
                        .content("{\"version\":5,\"persona\":{\"discapacidadOtra\":\"Sin marcar otra\"}}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detalles['persona.discapacidadOtra']").exists());
        // Lo que ya estaba se conserva al cambiar otro campo.
        mockMvc.perform(patch(ruta).header("Authorization", psicologia).contentType(APPLICATION_JSON)
                        .content("{\"version\":5,\"persona\":{\"barrio\":\"Centro\"}}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.persona.barrio").value("Centro"))
                .andExpect(jsonPath("$.persona.municipio").value("05001"));
        assertEquals(false, leer("/alma/atenciones-aph/" + ATENCION, admin).path("persona").has("barrio"));
    }

    @Test
    void contactoEfectivoEInicioDeLaAtencion() throws Exception {
        reglas.setContactoEfectivo(true);
        String intentos = "/alma/psicologia/novedades/" + ATENCION + "/intentos";
        String iniciar = "/alma/psicologia/novedades/" + ATENCION + "/iniciar-atencion";
        ObjectNode intento = json("""
                {"version":4,"fechaHora":"2026-01-01T10:00:00Z","resultado":"CONTACTO_EFECTIVO",
                 "nota":"La persona contestó"}
                """);

        registrarPrimerContacto(primerContacto(c -> { }))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.codigo").value("ATENCION_NO_INICIADA"));
        enviar(iniciar, psicologia, "{\"version\":4}")
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.codigo").value("CONTACTO_EFECTIVO_REQUERIDO"));

        enviar(intentos, psicologia, intento).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detalles.inicioAtencion").exists());
        enviar(intentos, psicologia, intento.deepCopy().put("inicioAtencion", "CONCERTADA"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.detalles.fechaConcertada").exists());
        enviar(intentos, psicologia, intento.deepCopy().put("inicioAtencion", "CONCERTADA")
                        .put("fechaConcertada", "2020-01-01T10:00:00Z"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.detalles.fechaConcertada").exists());
        enviar(intentos, psicologia, intento.deepCopy().put("inicioAtencion", "AHORA")
                        .put("fechaConcertada", "2099-01-01T10:00:00Z"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.detalles.fechaConcertada").exists());
        enviar(intentos, psicologia, intento.deepCopy().put("resultado", "NO_CONTESTA").put("inicioAtencion", "AHORA"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.detalles.inicioAtencion").exists());

        enviar(intentos, psicologia, intento.deepCopy().put("inicioAtencion", "CONCERTADA")
                        .put("fechaConcertada", "2099-01-01T10:00:00Z"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.estado").value("PENDIENTE_PSICOLOGIA"))
                .andExpect(jsonPath("$.intentosRealizados").value(1))
                .andExpect(jsonPath("$.contactoEfectivo.inicioAtencion").value("CONCERTADA"))
                .andExpect(jsonPath("$.contactoEfectivo.fechaConcertada").value("2099-01-01T10:00:00Z"))
                .andExpect(jsonPath("$.contactoEfectivo.autor").isNotEmpty())
                .andExpect(jsonPath("$.atencionIniciada").value(false))
                .andExpect(jsonPath("$.version").value(5));
        em.flush();
        mockMvc.perform(get("/alma/bandeja/psicologia").header("Authorization", psicologia)
                        .param("documento", DOCUMENTO))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].atencionConcertada").value("2099-01-01T10:00:00Z"));
        // El contacto efectivo no vuelve en la atención que lee APH.
        assertEquals(false, leer("/alma/atenciones-aph/" + ATENCION, admin).has("contactoEfectivo"));

        registrarPrimerContacto(primerContacto(c -> c.put("version", 5)))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.codigo").value("ATENCION_NO_INICIADA"));
        enviar(iniciar, psicologia, "{\"version\":4}").andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("CONFLICTO_VERSION"));
        enviar(iniciar, admin, "{\"version\":5}").andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.codigo").value("NOVEDAD_NO_TOMADA"));
        enviar(iniciar, bearer("revisor@udea.edu.co"), "{\"version\":5}").andExpect(status().isForbidden());
        enviar(iniciar, psicologia, "{\"version\":5}").andExpect(status().isOk())
                .andExpect(jsonPath("$.atencionIniciada").value(true))
                .andExpect(jsonPath("$.version").value(6));
        // Repetirlo no cambia nada, aunque la versión enviada sea vieja.
        enviar(iniciar, psicologia, "{\"version\":5}").andExpect(status().isOk())
                .andExpect(jsonPath("$.version").value(6));
        em.flush();
        mockMvc.perform(get("/alma/bandeja/psicologia").header("Authorization", psicologia)
                        .param("documento", DOCUMENTO))
                .andExpect(jsonPath("$.items[0].atencionConcertada").doesNotExist());
        registrarPrimerContacto(primerContacto(c -> c.put("version", 6))).andExpect(status().isCreated());
    }

    @Test
    void elContactoEfectivoQueIniciaAhoraNoPideJustificacionNiCierra() throws Exception {
        // Cuatro intentos previos: el siguiente sería el quinto y último del protocolo.
        Long atencion = jdbc.queryForObject("SELECT id FROM atencionalmaaph WHERE codigo=?", Long.class, ATENCION);
        for (int numero = 1; numero <= 4; numero++) {
            jdbc.update("""
                    INSERT INTO intentocontactopsicologia
                        (idatencionalmaaph,numero,protocolo,fechahora,resultado,nota,idusuario)
                    VALUES (?,?,'ADICIONAL',now(),'NO_CONTESTA','Nota de prueba',3)
                    """, atencion, numero);
        }
        enviar("/alma/psicologia/novedades/" + ATENCION + "/intentos", psicologia, """
                {"version":4,"fechaHora":"2026-01-01T10:00:00Z","resultado":"CONTACTO_EFECTIVO",
                 "nota":"La persona contestó","inicioAtencion":"AHORA"}
                """)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.estado").value("PENDIENTE_PSICOLOGIA"))
                .andExpect(jsonPath("$.intentosRealizados").value(5))
                .andExpect(jsonPath("$.atencionIniciada").value(true))
                .andExpect(jsonPath("$.contactoEfectivo.fechaConcertada").doesNotExist());
    }

    @Test
    void reservaElNumeroDelCasoYElCasoNaceConEse() throws Exception {
        String reserva = "/alma/psicologia/novedades/" + ATENCION + "/reserva-caso";
        enviar(reserva, admin, "{}").andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.codigo").value("NOVEDAD_NO_TOMADA"));
        enviar(reserva, bearer("revisor@udea.edu.co"), "{}").andExpect(status().isForbidden());
        String numero = objectMapper.readTree(enviar(reserva, psicologia, "{}")
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString())
                .path("numeroCaso").asText();
        enviar(reserva, psicologia, "{}").andExpect(status().isOk())
                .andExpect(jsonPath("$.numeroCaso").value(numero));
        JsonNode novedad = leer("/alma/psicologia/novedades/" + ATENCION, psicologia);
        assertEquals(numero, novedad.path("numeroCasoReservado").asText());
        // Reservar no sube la versión de la novedad.
        assertEquals(4, novedad.path("version").asInt());
        assertEquals(numero, abrirCaso());

        // Con un caso activo de la misma persona no se reserva otro número sin decidir antes.
        novedad("ALMA-2094-000002", DOCUMENTO);
        enviar("/alma/psicologia/novedades/ALMA-2094-000002/reserva-caso", psicologia, "{}")
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.codigo").value("CASO_ACTIVO_EXISTENTE"))
                .andExpect(jsonPath("$.detalles.numeroCaso").value(numero));
        // Una novedad que ya no está pendiente no reserva.
        enviar(reserva, psicologia, "{}").andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.codigo").value("NOVEDAD_CERRADA"));
    }

    @Test
    void controlesConRegistroYRemisionesDelCaso() throws Exception {
        reglas.setControlesVioleta(true);
        // Remisión abierta sobre la novedad, antes del primer contacto.
        enviar("/alma/rutas-externas", psicologia, """
                {"tipoContexto":"ATENCION_APH","idContexto":"%s","entidad":"OTRA","entidadOtra":"Comisaría de familia",
                 "motivo":"Motivo de la remisión","fechaActivacion":"2026-12-01","numeroControl":1}
                """.formatted(ATENCION)).andExpect(status().is2xxSuccessful());
        String numeroCaso = abrirCaso();
        String seguimientos = "/alma/casos/" + numeroCaso + "/seguimientos";

        // El expediente ve las remisiones de las atenciones vinculadas, y no deja repetir el destino abierto.
        em.flush();
        mockMvc.perform(get("/alma/rutas-externas").header("Authorization", psicologia)
                        .param("tipoContexto", "CASO").param("idContexto", numeroCaso))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].idContexto").value(ATENCION))
                .andExpect(jsonPath("$[0].numeroControl").value(1));
        enviar("/alma/rutas-externas", psicologia, """
                {"tipoContexto":"CASO","idContexto":"%s","entidad":"OTRA","entidadOtra":"comisaría de familia",
                 "motivo":"Motivo de la remisión","fechaActivacion":"2026-12-01","numeroControl":2,
                 "consentimiento":%s}
                """.formatted(numeroCaso, CONSENTIMIENTO))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("REMISION_YA_ABIERTA"));
        enviar("/alma/derivaciones/internas", psicologia, """
                {"tipoContexto":"CASO","idContexto":"%s","destino":"TELEPSIQUIATRIA",
                 "motivo":"Motivo de la remisión","numeroControl":2,"consentimiento":%s}
                """.formatted(numeroCaso, CONSENTIMIENTO))
                .andExpect(status().is2xxSuccessful())
                .andExpect(jsonPath("$.numeroControl").value(2))
                .andExpect(jsonPath("$.perfilOrigen").value("PSICOLOGIA"));
        em.flush();
        mockMvc.perform(get("/alma/derivaciones/internas").header("Authorization", psicologia)
                        .param("tipoContexto", "CASO").param("idContexto", numeroCaso))
                .andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(1)));

        int version = leer("/alma/casos/" + numeroCaso, psicologia).path("version").asInt();
        ObjectNode control = json("""
                {"nota":"Nota del control","valoracionRiesgo":"MEDIO","deseaContinuar":true,
                 "proximoControl":"2099-12-15T10:00:00Z",
                 "registro":{"persona":{"primerNombre":"Persona","primerApellido":"De Prueba",
                                        "barrio":"Centro","departamento":"05","municipio":"05001",
                                        "telefonoPrincipal":"3009876543"},
                             "valoracionRiesgo":{"nivel":"BAJO","descripcion":"Descripción del control"},
                             "dimensiones":["DIM_01"],
                             "relacionadaConViolencias":true,
                             "tipologiaViolencias":[{"tipo":"FISICA","subtipos":[]}],
                             "presuntoAgresor":{"nombres":"Juan Carlos","apellidos":"Pérez Gómez",
                                                "vinculo":"OTRO","vinculoOtro":"Vecino"},
                             "evaluacion":{"diagnosticoPrincipal":"F320","tipoDiagnostico":"CONFIRMADO"}}}
                """).put("version", version);

        ObjectNode malo = control.deepCopy();
        ((ObjectNode) malo.get("registro").get("persona")).put("municipio", "17001");
        ((ObjectNode) malo.get("registro").get("evaluacion")).remove("tipoDiagnostico");
        ((ObjectNode) malo.get("registro").get("valoracionRiesgo")).put("nivel", "EXTREMO");
        ((ObjectNode) malo.get("registro").get("presuntoAgresor")).remove("vinculoOtro");
        ((ObjectNode) malo.get("registro").get("persona")).put("telefonoPrincipal", "abc");
        enviar(seguimientos, psicologia, malo).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detalles['registro.persona.municipio']").exists())
                .andExpect(jsonPath("$.detalles['registro.evaluacion.tipoDiagnostico']").exists())
                .andExpect(jsonPath("$.detalles['registro.valoracionRiesgo.nivel']").exists())
                .andExpect(jsonPath("$.detalles['registro.presuntoAgresor.vinculoOtro']").exists())
                .andExpect(jsonPath("$.detalles['registro.persona.telefonoPrincipal']").exists());
        ObjectNode desconocido = control.deepCopy();
        ((ObjectNode) desconocido.get("registro")).put("acuerdos", "No va en el registro");
        enviar(seguimientos, psicologia, desconocido).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detalles['registro.acuerdos']").exists());

        enviar(seguimientos, psicologia, control).andExpect(status().isCreated())
                .andExpect(jsonPath("$.seguimientos[0].registro.valoracionRiesgo.nivel").value("BAJO"))
                .andExpect(jsonPath("$.seguimientos[0].registro.presuntoAgresor.primerNombre").value("Juan"))
                .andExpect(jsonPath("$.seguimientos[0].registro.presuntoAgresor.segundoNombre").value("Carlos"))
                .andExpect(jsonPath("$.seguimientos[0].registro.presuntoAgresor.segundoApellido").value("Gómez"))
                .andExpect(jsonPath("$.seguimientos[0].registro.presuntoAgresor.nombres").value("Juan Carlos"))
                .andExpect(jsonPath("$.seguimientos[0].registro.diagnosticoPrincipalNombre")
                        .value("Episodio depresivo leve"))
                .andExpect(jsonPath("$.seguimientos[0].registro.tipologiaViolencias[0].tipo").value("FISICA"))
                // Lo que el control cambió de la persona queda vigente en el expediente.
                .andExpect(jsonPath("$.persona.barrio").value("Centro"))
                .andExpect(jsonPath("$.persona.telefonoPrincipal").value("3009876543"));
        assertEquals(false, leer("/alma/atenciones-aph/" + ATENCION, admin).path("persona").has("barrio"));

        // Un seguimiento sin registro sigue funcionando como antes.
        int siguiente = leer("/alma/casos/" + numeroCaso, psicologia).path("version").asInt();
        enviar(seguimientos, psicologia, """
                {"version":%d,"nota":"Nota sin registro","valoracionRiesgo":"BAJO","deseaContinuar":true,
                 "proximoControl":"2099-12-20T10:00:00Z"}
                """.formatted(siguiente)).andExpect(status().isCreated())
                .andExpect(jsonPath("$.seguimientos[1].registro").doesNotExist());
    }

    @Test
    void laBandejaMezclaLosControlesYSePuedenTomar() throws Exception {
        String numeroCaso = abrirCaso();
        String tomar = "/alma/casos/" + numeroCaso + "/control/tomar";
        em.flush();

        // Sin la regla no hay controles en la bandeja ni filtro por tipo.
        mockMvc.perform(get("/alma/bandeja/psicologia").header("Authorization", psicologia)
                        .param("documento", DOCUMENTO))
                .andExpect(status().isOk()).andExpect(jsonPath("$.total").value(0));
        mockMvc.perform(get("/alma/bandeja/psicologia").header("Authorization", psicologia)
                        .param("tipo", "SEGUIMIENTO"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.detalles.tipo").exists());

        reglas.setSeguimientosEnBandeja(true);
        novedad("ALMA-2094-000003", "7780000003");
        mockMvc.perform(get("/alma/bandeja/psicologia").header("Authorization", psicologia)
                        .param("documento", DOCUMENTO).param("estado", "PENDIENTE_PSICOLOGIA"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].tipo").value("SEGUIMIENTO"))
                .andExpect(jsonPath("$.items[0].estado").value("EN_SEGUIMIENTO"))
                .andExpect(jsonPath("$.items[0].control.numeroCaso").value(numeroCaso))
                .andExpect(jsonPath("$.items[0].control.numeroControl").value(2))
                .andExpect(jsonPath("$.items[0].control.proximoControl").value("2099-12-01T10:00:00Z"))
                .andExpect(jsonPath("$.items[0].sla.venceEn").value("2099-12-01T10:00:00Z"))
                .andExpect(jsonPath("$.items[0].persona.nombreCompleto").value("Persona De Prueba"))
                .andExpect(jsonPath("$.items[0].tomadaPorMi").value(true))
                .andExpect(jsonPath("$.items[0].canalIngreso").value("LLAMADA"));
        mockMvc.perform(get("/alma/bandeja/psicologia").header("Authorization", psicologia)
                        .param("documento", "778000000").param("sort", "tipo,asc"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(2))
                .andExpect(jsonPath("$.items[0].tipo").value("NOVEDAD"))
                .andExpect(jsonPath("$.items[0].control").doesNotExist())
                .andExpect(jsonPath("$.items[1].tipo").value("SEGUIMIENTO"));
        mockMvc.perform(get("/alma/bandeja/psicologia").header("Authorization", psicologia)
                        .param("documento", "778000000").param("tipo", "NOVEDAD"))
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[*].tipo", not(hasItem("SEGUIMIENTO"))));
        mockMvc.perform(get("/alma/bandeja/psicologia").header("Authorization", psicologia)
                        .param("documento", "778000000").param("tipo", "SEGUIMIENTO"))
                .andExpect(jsonPath("$.total").value(1));
        // Los controles no tienen semáforo de primer contacto ni son filas cerradas.
        for (String[] filtro : new String[][]{{"semaforo", "VERDE"}, {"estado", "CERRADO"}}) {
            mockMvc.perform(get("/alma/bandeja/psicologia").header("Authorization", psicologia)
                            .param("documento", DOCUMENTO).param(filtro[0], filtro[1]))
                    .andExpect(jsonPath("$.total").value(0));
        }

        int version = leer("/alma/casos/" + numeroCaso, psicologia).path("version").asInt();
        assertEquals(true, leer("/alma/casos/" + numeroCaso, psicologia).path("controlAMiCargo").asBoolean());
        assertEquals(false, leer("/alma/casos/" + numeroCaso, admin).path("controlAMiCargo").asBoolean());
        enviar(tomar, bearer("revisor@udea.edu.co"), "{\"version\":" + version + "}")
                .andExpect(status().isForbidden());
        enviar(tomar, admin, "{\"version\":" + (version + 7) + "}").andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("CONFLICTO_VERSION"));
        // Quien ya lo tiene a cargo lo recibe igual, sin cambios.
        enviar(tomar, psicologia, "{\"version\":" + version + "}").andExpect(status().isOk())
                .andExpect(jsonPath("$.version").value(version));
        enviar(tomar, admin, "{\"version\":" + version + "}").andExpect(status().isOk())
                .andExpect(jsonPath("$.controlAMiCargo").value(true))
                .andExpect(jsonPath("$.version").value(version + 1));
        assertEquals(false, leer("/alma/casos/" + numeroCaso, psicologia).path("controlAMiCargo").asBoolean());
        mockMvc.perform(get("/alma/bandeja/psicologia").header("Authorization", psicologia)
                        .param("documento", DOCUMENTO))
                .andExpect(jsonPath("$.items[0].tomadaPorMi").value(false));

        // Sin control programado no hay nada que tomar; con el caso cerrado, tampoco.
        enviar("/alma/casos/" + numeroCaso + "/seguimientos", admin, """
                {"version":%d,"nota":"La persona no continúa","valoracionRiesgo":"BAJO","deseaContinuar":false}
                """.formatted(version + 1)).andExpect(status().isCreated());
        enviar(tomar, psicologia, "{\"version\":" + (version + 2) + "}")
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.codigo").value("CONTROL_NO_PROGRAMADO"));
        em.flush();
        mockMvc.perform(get("/alma/bandeja/psicologia").header("Authorization", psicologia)
                        .param("documento", DOCUMENTO))
                .andExpect(jsonPath("$.total").value(0));
        enviar("/alma/casos/" + numeroCaso + "/cierre", admin,
                "{\"version\":" + (version + 2) + ",\"motivo\":\"OBJETIVOS_CUMPLIDOS\"}")
                .andExpect(status().isOk());
        enviar(tomar, psicologia, "{\"version\":" + (version + 3) + "}")
                .andExpect(status().isUnprocessableEntity()).andExpect(jsonPath("$.codigo").value("CASO_CERRADO"));
    }
}
