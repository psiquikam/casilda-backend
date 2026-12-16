package co.edu.udea.casilda.integration;

import co.edu.udea.casilda.model.entity.uad.UadEvento;
import co.edu.udea.casilda.repository.uad.UadCasoRepository;
import co.edu.udea.casilda.repository.uad.UadConsecutivoRepository;
import co.edu.udea.casilda.repository.uad.UadEventoRepository;
import co.edu.udea.casilda.repository.uad.UadNoticiaRepository;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.jdbc.Sql;

import java.util.List;
import java.util.UUID;

import static org.hamcrest.Matchers.matchesPattern;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Autorización y reglas UAD de punta a punta: rutas registradas en {@code endpoint}, roles reales en el JWT,
 * visibilidad por equipo en el servidor y radicación NDA/NDI. Requiere Docker (Testcontainers).
 */
// Un @Sql en la subclase reemplaza al de IntegrationTestBase (no se heredan ni se combinan): se declaran ambas semillas.
@Sql(scripts = {"/sql/integration-seed.sql", "/sql/uad-integration-seed.sql"}, executionPhase = Sql.ExecutionPhase.BEFORE_TEST_METHOD)
class UadIntegrationTest extends IntegrationTestBase {

    private static final String E3 = "uad.e3@udea.edu.co";
    private static final String E4 = "uad.e4@udea.edu.co";
    private static final String ADMIN = "admin@udea.edu.co";
    private static final String COORD = "uad.coord@udea.edu.co";
    private static final String USUARIO = "user@udea.edu.co";
    private static final java.util.concurrent.atomic.AtomicInteger ORIGEN = new java.util.concurrent.atomic.AtomicInteger(1);

    @Autowired
    private UadNoticiaRepository noticias;

    @Autowired
    private UadEventoRepository eventos;

    @Autowired
    private UadConsecutivoRepository contadores;

    @Autowired
    private UadCasoRepository casosUad;

    private String radicarNda(final String authorization) throws Exception {
        var peticion = post("/uad/noticias-anonimas").contentType(APPLICATION_JSON)
                .header("X-Forwarded-For", "10.0.%d.%d".formatted(ORIGEN.get() / 250, ORIGEN.getAndIncrement() % 250 + 1))
                .content("{\"descripcionHechos\":\"Relato ficticio de prueba con detalle suficiente.\",\"vinculacionDeclarada\":\"DOCENTE_CATEDRA\"}");
        if (authorization != null) peticion = peticion.header("Authorization", authorization);
        final String cuerpo = mockMvc.perform(peticion)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.consecutivo", matchesPattern("NDA-\\d{4}-\\d{6}")))
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(cuerpo).get("consecutivo").asText();
    }

    private List<String> consecutivos(final String email, final String tipo) throws Exception {
        final String cuerpo = mockMvc.perform(get("/uad/noticias").param("tipo", tipo).param("size", "50").header("Authorization", bearer(email)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        final List<String> lista = new java.util.ArrayList<>();
        objectMapper.readTree(cuerpo).get("content").forEach(n -> lista.add(n.get("consecutivo").asText()));
        return lista;
    }

    private String radicarNdiDocente() throws Exception {
        return radicarNdiDocente(null);
    }

    /** Con {@code authorization}, el reporte queda a nombre de esa cuenta (puede responder solicitudes, T5). */
    private String radicarNdiDocente(final String authorization) throws Exception {
        var peticion = post("/reportes").contentType(APPLICATION_JSON);
        if (authorization != null) peticion = peticion.header("Authorization", authorization);
        final String cuerpo = mockMvc.perform(peticion.content("""
                        {
                          "tipoDocumentoId": 1,
                          "numeroDocumento": "1020304050",
                          "fechaNacimiento": "1999-03-14",
                          "tipoLugar": "interno",
                          "campusId": 1,
                          "descripcionHechos": "Relato ficticio dirigido a la UAD.",
                          "rutaActivacionId": 2,
                          "presuntoAgresor": { "primerNombre": "Persona", "primerApellido": "Ficticia", "vinculoUniversidadId": 6 }
                        }
                        """))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        final Long reporteId = objectMapper.readTree(cuerpo).get("id").asLong();
        return noticias.findByReporteCasoId(reporteId).orElseThrow().getConsecutivo();
    }

    @Test
    void ndaPublicaSinSesionYVisibleAAmbosEquipos() throws Exception {
        final String consecutivo = radicarNda(null);
        assertTrue(consecutivos(E3, "NDA").contains(consecutivo));
        assertTrue(consecutivos(E4, "NDA").contains(consecutivo));
    }

    @Test
    void ndaConSesionAbiertaNoAsociaIdentidad() throws Exception {
        final String consecutivo = radicarNda(bearer("user@udea.edu.co"));
        final var noticia = noticias.findAll().stream().filter(n -> n.getConsecutivo().equals(consecutivo)).findFirst().orElseThrow();
        assertNull(noticia.getReporteCaso());
        final List<UadEvento> historial = eventos.findByNoticiaIdOrderByFechaAscIdAsc(noticia.getId());
        assertEquals(1, historial.size());
        assertNull(historial.get(0).getProfesional());
        // Auditable: ni la noticia, ni su evento, ni el contador guardan el email de la sesión.
        assertEquals("ANONYMOUS", noticia.getCreatedBy());
        assertEquals("ANONYMOUS", noticia.getModifiedBy());
        assertEquals("ANONYMOUS", historial.get(0).getCreatedBy());
        final String clave = consecutivo.substring(0, 8);
        assertEquals("ANONYMOUS", contadores.findById(clave).orElseThrow().getModifiedBy());
    }

    @Test
    void reporteConRutaUadCreaNdiVisibleSoloAlEquipoCompetente() throws Exception {
        final String consecutivo = radicarNdiDocente();
        assertTrue(consecutivo.matches("NDI-\\d{4}-\\d{6}"));
        assertTrue(consecutivos(E3, "NDI").contains(consecutivo));
        assertFalse(consecutivos(E4, "NDI").contains(consecutivo));
    }

    @Test
    void otroEquipoRecibe404YLaDecisionUsaVersion() throws Exception {
        final String consecutivo = radicarNdiDocente();
        final UUID id = noticias.findAll().stream().filter(n -> n.getConsecutivo().equals(consecutivo)).findFirst().orElseThrow().getId();

        mockMvc.perform(get("/uad/noticias/" + id).header("Authorization", bearer(E4))).andExpect(status().isNotFound());

        final JsonNode detalle = objectMapper.readTree(mockMvc.perform(get("/uad/noticias/" + id).header("Authorization", bearer(E3)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.casoId").doesNotExist())
                .andReturn().getResponse().getContentAsString());
        final long version = detalle.get("version").asLong();
        final String decision = """
                {"tipo":"CONTINUAR_TRAMITE","version":%d,"continuarTramite":{"modoCaso":"CREAR_NUEVO"}}""".formatted(version);

        mockMvc.perform(post("/uad/noticias/" + id + "/decisiones").header("Authorization", bearer(E3)).contentType(APPLICATION_JSON).content(decision))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.noticia.estado").value("PROCEDE_TRAMITE"))
                .andExpect(jsonPath("$.noticia.casoId", matchesPattern("CAS-[A-Z2-9]{10}")))
                .andExpect(jsonPath("$.casoUad.equipoResponsable").value("EQUIPO_3"));

        // Auditable: la decisión queda a nombre de quien la tomó.
        final var decidida = noticias.findById(id).orElseThrow();
        assertEquals(E3, decidida.getModifiedBy());
        assertEquals(E3, casosUad.findById(decidida.getCasoUad().getId()).orElseThrow().getCreatedBy());

        mockMvc.perform(post("/uad/noticias/" + id + "/decisiones").header("Authorization", bearer(E3)).contentType(APPLICATION_JSON).content(decision))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("NOTICIA_YA_DECIDIDA"));
    }

    /** Radica una NDI de un docente, la admite el Equipo 3 y devuelve el id del caso UAD. */
    private String admitirCasoDocente() throws Exception {
        final String consecutivo = radicarNdiDocente();
        final UUID id = noticias.findAll().stream().filter(n -> n.getConsecutivo().equals(consecutivo)).findFirst().orElseThrow().getId();
        final long version = objectMapper.readTree(mockMvc.perform(get("/uad/noticias/" + id).header("Authorization", bearer(E3)))
                .andReturn().getResponse().getContentAsString()).get("version").asLong();
        final String cuerpo = mockMvc.perform(post("/uad/noticias/" + id + "/decisiones").header("Authorization", bearer(E3)).contentType(APPLICATION_JSON)
                        .content("""
                                {"tipo":"CONTINUAR_TRAMITE","version":%d,"continuarTramite":{"modoCaso":"CREAR_NUEVO"}}""".formatted(version)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(cuerpo).get("casoUad").get("casoUadId").asText();
    }

    private long versionCaso(final String email, final String casoUadId) throws Exception {
        return objectMapper.readTree(mockMvc.perform(get("/uad/casos/" + casoUadId).header("Authorization", bearer(email)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString()).get("version").asLong();
    }

    private List<String> casosEnBandeja(final String email) throws Exception {
        final String cuerpo = mockMvc.perform(get("/uad/casos").param("size", "50").header("Authorization", bearer(email)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        final List<String> lista = new java.util.ArrayList<>();
        objectMapper.readTree(cuerpo).get("content").forEach(n -> lista.add(n.get("casoUadId").asText()));
        return lista;
    }

    @Test
    void gestionDelCasoDeInstruccionADecisionYRemision() throws Exception {
        final String caso = admitirCasoDocente();
        final String base = "/uad/casos/" + caso;

        // Instrucción: solo el Equipo 3 (instructor de personal) lo tiene en su bandeja.
        assertTrue(casosEnBandeja(E3).contains(caso));
        assertFalse(casosEnBandeja(E4).contains(caso));
        mockMvc.perform(get(base).header("Authorization", bearer(E4))).andExpect(status().isNotFound());
        mockMvc.perform(get(base + "/actuaciones/catalogo").header("Authorization", bearer(E3)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.codigo == 'INDAGACION_PREVIA')].ejecutable").value(true))
                .andExpect(jsonPath("$[?(@.codigo == 'FALLO')]").isEmpty());

        // Una actuación ordinaria no cambia la fase, pero sí la versión.
        long version = versionCaso(E3, caso);
        mockMvc.perform(post(base + "/actuaciones").header("Authorization", bearer(E3)).contentType(APPLICATION_JSON)
                        .content("{\"actuaciones\":[\"PLIEGO_CARGOS\"],\"version\":%d}".formatted(version)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.caso.faseActual").value("INSTRUCCION"))
                .andExpect(jsonPath("$.caso.version").value(version + 1))
                .andExpect(jsonPath("$.eventos[0].tipo").value("ACTUACION"));
        // Con la versión vieja: 409.
        mockMvc.perform(post(base + "/actuaciones").header("Authorization", bearer(E3)).contentType(APPLICATION_JSON)
                        .content("{\"actuaciones\":[\"PRACTICA_PRUEBAS\"],\"version\":%d}".formatted(version)))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("CONFLICTO_VERSION"));

        version = versionCaso(E3, caso);
        mockMvc.perform(patch(base + "/expediente").header("Authorization", bearer(E3)).contentType(APPLICATION_JSON)
                        .content("{\"expedienteUad\":\"UAD-2026-0099\",\"version\":%d}".formatted(version)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.caso.expedienteUad").value("UAD-2026-0099"));

        // Traslado: el caso sale de la bandeja del Equipo 3 y llega a la del Equipo 4 con su historial.
        version = versionCaso(E3, caso);
        mockMvc.perform(post(base + "/traslado-decision").header("Authorization", bearer(E3)).contentType(APPLICATION_JSON)
                        .content("{\"confirmaTraslado\":true,\"version\":%d}".formatted(version)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.visibleParaUsuario").value(false))
                .andExpect(jsonPath("$.caso").doesNotExist())
                .andExpect(jsonPath("$.notificaciones[0].estado").value(org.hamcrest.Matchers.not("ENVIADA")));
        mockMvc.perform(get(base).header("Authorization", bearer(E3))).andExpect(status().isNotFound());
        assertTrue(casosEnBandeja(E4).contains(caso));
        mockMvc.perform(get(base).header("Authorization", bearer(E4)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.faseActual").value("DECISION"))
                .andExpect(jsonPath("$.equipoResponsable").value("EQUIPO_4"))
                .andExpect(jsonPath("$.expedienteUad").value("UAD-2026-0099"));
        mockMvc.perform(get(base + "/historial").header("Authorization", bearer(E4)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].tipo", org.hamcrest.Matchers.hasItems("CASO_CREADO", "ACTUACION", "EXPEDIENTE_ACTUALIZADO", "TRASLADO_FASE")));
        mockMvc.perform(get(base + "/evidencias").header("Authorization", bearer(E4))).andExpect(status().isOk());

        // Remisión por competencia: termina la gestión UAD y el caso sale de la bandeja activa.
        version = versionCaso(E4, caso);
        mockMvc.perform(post(base + "/remisiones-competencia").header("Authorization", bearer(E4)).contentType(APPLICATION_JSON)
                        .content("{\"entidadDestinatariaCodigo\":\"FISCALIA\",\"fechaRemision\":\"%s\",\"version\":%d}"
                                .formatted(java.time.LocalDate.now(java.time.ZoneId.of("America/Bogota")), version)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.caso.estadoGestion").value("FINALIZADA"))
                .andExpect(jsonPath("$.caso.motivoFinGestion").value("REMITIDA_POR_COMPETENCIA"));
        assertFalse(casosEnBandeja(E4).contains(caso));
        assertEquals(E4, casosUad.findById(UUID.fromString(caso)).orElseThrow().getModifiedBy());
    }

    @Test
    void autorizacionPorRol() throws Exception {
        // Profesional del Equipo de Atención: la ruta no lo autoriza.
        mockMvc.perform(get("/uad/contexto").header("Authorization", bearer("profesional@udea.edu.co"))).andExpect(status().isForbidden());
        // ADMIN (P2, entrega 4): actúa como ambos equipos.
        mockMvc.perform(get("/uad/contexto").header("Authorization", bearer(ADMIN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.equipos", org.hamcrest.Matchers.contains("EQUIPO_3", "EQUIPO_4")))
                .andExpect(jsonPath("$.coordinacion").value(false))
                .andExpect(jsonPath("$.capacidades", org.hamcrest.Matchers.hasItems("EVALUAR_NOTICIA", "GESTIONAR_CASO")))
                .andExpect(jsonPath("$.capacidades", org.hamcrest.Matchers.not(org.hamcrest.Matchers.hasItem("LECTURA_GLOBAL"))));
        // Coordinación: solo lectura global.
        mockMvc.perform(get("/uad/contexto").header("Authorization", bearer(COORD)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.coordinacion").value(true))
                .andExpect(jsonPath("$.equipos").isEmpty())
                .andExpect(jsonPath("$.capacidades", org.hamcrest.Matchers.containsInAnyOrder("VER_NDI", "VER_NDA", "VER_CASOS", "LECTURA_GLOBAL")));
        mockMvc.perform(get("/uad/noticias").param("tipo", "NDA").header("Authorization", bearer(ADMIN))).andExpect(status().isOk());
        mockMvc.perform(get("/uad/casos").header("Authorization", bearer(COORD))).andExpect(status().isOk());
        // Sin sesión: denegado.
        mockMvc.perform(get("/uad/noticias").param("tipo", "NDA")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/uad/casos")).andExpect(status().isUnauthorized());
        // T4: enum inválido en query → 400 VALIDACION (antes 500).
        mockMvc.perform(get("/uad/noticias").param("tipo", "OTRO").header("Authorization", bearer(E3)))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.codigo").value("VALIDACION"));
    }

    @Test
    void adminActuaComoAmbosEquiposYCoordinacionSoloLee() throws Exception {
        final String consecutivo = radicarNdiDocente();
        final UUID id = noticias.findAll().stream().filter(n -> n.getConsecutivo().equals(consecutivo)).findFirst().orElseThrow().getId();
        // La NDI de un docente solo la ve el Equipo 3, pero ADMIN y coordinación la leen.
        assertTrue(consecutivos(ADMIN, "NDI").contains(consecutivo));
        assertTrue(consecutivos(COORD, "NDI").contains(consecutivo));
        final JsonNode vistaCoord = objectMapper.readTree(mockMvc.perform(get("/uad/noticias/" + id).header("Authorization", bearer(COORD)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accionesDisponibles", org.hamcrest.Matchers.not(org.hamcrest.Matchers.hasItem("CONTINUAR_TRAMITE"))))
                .andExpect(jsonPath("$.motivosNoDisponible.CONTINUAR_TRAMITE").value("Su rol es de solo consulta."))
                .andReturn().getResponse().getContentAsString());
        final long version = vistaCoord.get("version").asLong();
        final String continuar = """
                {"tipo":"CONTINUAR_TRAMITE","version":%d,"continuarTramite":{"modoCaso":"CREAR_NUEVO"}}""".formatted(version);
        // Escritura de la coordinación: 403 SIN_PERMISO en el filtro (la ruta POST no está autorizada para su rol).
        mockMvc.perform(post("/uad/noticias/" + id + "/decisiones").header("Authorization", bearer(COORD)).contentType(APPLICATION_JSON).content(continuar))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.codigo").value("SIN_PERMISO"));
        // ADMIN decide: firma con el equipo instructor y la decisión queda estructurada.
        final String caso = objectMapper.readTree(mockMvc.perform(post("/uad/noticias/" + id + "/decisiones").header("Authorization", bearer(ADMIN))
                                .contentType(APPLICATION_JSON).content(continuar))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.noticia.decision.tipo").value("CONTINUAR_TRAMITE"))
                        .andExpect(jsonPath("$.noticia.decision.equipo").value("EQUIPO_3"))
                        .andReturn().getResponse().getContentAsString())
                .get("casoUad").get("casoUadId").asText();
        final String base = "/uad/casos/" + caso;

        // Remisión a la Ruta por ADMIN: la gestión sigue activa y queda en remisionesRuta.
        long v = versionCaso(ADMIN, caso);
        mockMvc.perform(post(base + "/remisiones-ruta").header("Authorization", bearer(ADMIN)).contentType(APPLICATION_JSON)
                        .content("{\"actorDestino\":\"LINEA_ALMA\",\"motivo\":\"Requiere acompañamiento psicosocial.\",\"version\":%d}".formatted(v)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.caso.estadoGestion").value("ACTIVA"))
                .andExpect(jsonPath("$.caso.version").value(v + 1))
                .andExpect(jsonPath("$.caso.remisionesRuta[0].actorDestino").value("LINEA_ALMA"))
                .andExpect(jsonPath("$.caso.remisionesRuta[0].estadoRecepcion").value("PENDIENTE_RECEPCION"))
                .andExpect(jsonPath("$.eventos[0].tipo").value("REMISION_RUTA"))
                .andExpect(jsonPath("$.notificaciones[0].evento").value("REMISION_INTERNA"))
                .andExpect(jsonPath("$.notificaciones[0].destinatario").value("ACTOR_DESTINO"));
        // Motivo corto: 400 VALIDACION de @Valid con codigo.
        mockMvc.perform(post(base + "/remisiones-ruta").header("Authorization", bearer(E3)).contentType(APPLICATION_JSON)
                        .content("{\"actorDestino\":\"SEGURIDAD\",\"motivo\":\"corto\",\"version\":%d}".formatted(v + 1)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("VALIDACION"))
                .andExpect(jsonPath("$.validationErrors.motivo").exists());
        // Coordinación: lee el caso y su catálogo, pero no ejecuta nada.
        mockMvc.perform(get(base + "/actuaciones/catalogo").header("Authorization", bearer(COORD)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.ejecutable == true)]").isEmpty());
        mockMvc.perform(post(base + "/remisiones-ruta").header("Authorization", bearer(COORD)).contentType(APPLICATION_JSON)
                        .content("{\"actorDestino\":\"SEGURIDAD\",\"motivo\":\"Motivo suficiente para remitir.\",\"version\":%d}".formatted(v + 1)))
                .andExpect(status().isForbidden());

        // Remisión por competencia (Equipo 3) y lectura de finalizados con estadoGestion.
        v = versionCaso(E3, caso);
        mockMvc.perform(post(base + "/remisiones-competencia").header("Authorization", bearer(E3)).contentType(APPLICATION_JSON)
                        .content("{\"entidadDestinatariaCodigo\":\"FISCALIA\",\"fechaRemision\":\"%s\",\"justificacion\":\"No es de la UAD.\",\"version\":%d}"
                                .formatted(java.time.LocalDate.now(java.time.ZoneId.of("America/Bogota")), v)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.caso.remision.entidadDestinatariaNombre").value("Fiscalía General de la Nación"))
                .andExpect(jsonPath("$.caso.remision.justificacion").value("No es de la UAD."));
        assertFalse(casosConFiltro(COORD, null).contains(caso));
        assertTrue(casosConFiltro(COORD, "FINALIZADA").contains(caso));
        assertTrue(casosConFiltro(ADMIN, "TODAS").contains(caso));
        // Los equipos no ven finalizados aunque pidan el filtro.
        assertFalse(casosConFiltro(E3, "FINALIZADA").contains(caso));
        mockMvc.perform(get(base).header("Authorization", bearer(COORD)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.estadoGestion").value("FINALIZADA"));
        mockMvc.perform(get("/uad/casos").param("estadoGestion", "OTRO").header("Authorization", bearer(COORD)))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.codigo").value("VALIDACION"));
    }

    private List<String> casosConFiltro(final String email, final String estadoGestion) throws Exception {
        var peticion = get("/uad/casos").param("size", "50").header("Authorization", bearer(email));
        if (estadoGestion != null) peticion = peticion.param("estadoGestion", estadoGestion);
        final String cuerpo = mockMvc.perform(peticion).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        final List<String> lista = new java.util.ArrayList<>();
        objectMapper.readTree(cuerpo).get("content").forEach(n -> lista.add(n.get("casoUadId").asText()));
        return lista;
    }

    /** B8 / diagnóstico 3.3: la UAD solicita información, el reportante responde en «Mis reportes» y la UAD ve la respuesta. */
    @Test
    void solicitarResponderEnMisReportesYLaUadVeLaRespuesta() throws Exception {
        final String consecutivo = radicarNdiDocente(bearer(USUARIO));
        final UUID id = noticias.findAll().stream().filter(n -> n.getConsecutivo().equals(consecutivo)).findFirst().orElseThrow().getId();
        final JsonNode detalle = objectMapper.readTree(mockMvc.perform(get("/uad/noticias/" + id).header("Authorization", bearer(E3)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accionesDisponibles", org.hamcrest.Matchers.hasItem("SOLICITAR_INFORMACION")))
                .andExpect(jsonPath("$.reportante.nombreCompleto").value("Usuario"))
                .andExpect(jsonPath("$.reportante.primerNombre").doesNotExist())
                .andReturn().getResponse().getContentAsString());
        final String fechaLimite = java.time.LocalDate.now(java.time.ZoneId.of("America/Bogota")).plusDays(5).toString();
        mockMvc.perform(post("/uad/noticias/" + id + "/decisiones").header("Authorization", bearer(E3)).contentType(APPLICATION_JSON)
                        .content("""
                                {"tipo":"SOLICITAR_INFORMACION","version":%d,"solicitudInformacion":{"tipoSolicitudCodigo":"ACLARACION_HECHOS",
                                 "informacionRequerida":"Indique la fecha aproximada de los hechos.","fechaLimite":"%s"}}"""
                                .formatted(detalle.get("version").asLong(), fechaLimite)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.noticia.estado").value("PENDIENTE_SUBSANACION"))
                .andExpect(jsonPath("$.noticia.decision.tipo").value("SOLICITAR_INFORMACION"));

        // El reportante ve su reporte con la solicitud pendiente y responde.
        final JsonNode lista = objectMapper.readTree(mockMvc.perform(get("/mis-reportes").header("Authorization", bearer(USUARIO)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        String codigo = null;
        for (JsonNode n : lista.get("content")) {
            if (consecutivo.equals(n.get("consecutivo").asText())) codigo = n.get("codigo").asText();
        }
        assertTrue(codigo != null, "El reporte debe aparecer en «Mis reportes»");
        final JsonNode mio = objectMapper.readTree(mockMvc.perform(get("/mis-reportes/" + codigo).header("Authorization", bearer(USUARIO)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.solicitudPendiente").value(true))
                .andReturn().getResponse().getContentAsString());
        final String solicitudId = mio.get("solicitudInformacion").get("solicitudId").asText();
        // solicitudId mal formado: 400 VALIDACION (T4), no 500.
        mockMvc.perform(multipart("/reportes/" + codigo + "/solicitudes-informacion/no-es-uuid/respuesta").param("respuesta", "x")
                        .header("Authorization", bearer(USUARIO)))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.codigo").value("VALIDACION"));
        mockMvc.perform(multipart("/reportes/" + codigo + "/solicitudes-informacion/" + solicitudId + "/respuesta")
                        .param("respuesta", "Ocurrió el 3 de noviembre en la tarde.")
                        .header("Authorization", bearer(USUARIO)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.solicitudPendiente").value(false));

        // La UAD ve la respuesta y el estado SUBSANACION_RECIBIDA.
        mockMvc.perform(get("/uad/noticias/" + id).header("Authorization", bearer(E3)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("SUBSANACION_RECIBIDA"))
                .andExpect(jsonPath("$.solicitudInformacion.respondida").value(true))
                .andExpect(jsonPath("$.solicitudInformacion.respuesta").value("Ocurrió el 3 de noviembre en la tarde."));
        mockMvc.perform(get("/uad/noticias/" + id + "/historial").header("Authorization", bearer(E3)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].tipo", org.hamcrest.Matchers.hasItems("SOLICITUD_INFORMACION", "SUBSANACION_RECIBIDA")));
    }

    @Test
    void reporteSinCuentaNoPermiteSolicitarInformacion() throws Exception {
        final String consecutivo = radicarNdiDocente();
        final UUID id = noticias.findAll().stream().filter(n -> n.getConsecutivo().equals(consecutivo)).findFirst().orElseThrow().getId();
        mockMvc.perform(get("/uad/noticias/" + id).header("Authorization", bearer(E3)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accionesDisponibles", org.hamcrest.Matchers.not(org.hamcrest.Matchers.hasItem("SOLICITAR_INFORMACION"))))
                .andExpect(jsonPath("$.motivosNoDisponible.SOLICITAR_INFORMACION").exists());
    }

    @Test
    void ndaLimitaEnviosPorOrigenEIgnoraTokenInvalido() throws Exception {
        final String cuerpo = "{\"descripcionHechos\":\"Relato ficticio de prueba con detalle suficiente.\"}";
        // Token vencido o inválido en ruta pública: se ignora (T3).
        mockMvc.perform(post("/uad/noticias-anonimas").contentType(APPLICATION_JSON).header("X-Forwarded-For", "192.0.2.10")
                        .header("Authorization", "Bearer token.invalido.x").content(cuerpo))
                .andExpect(status().isCreated());
        for (int i = 0; i < 2; i++) {
            mockMvc.perform(post("/uad/noticias-anonimas").contentType(APPLICATION_JSON).header("X-Forwarded-For", "192.0.2.10").content(cuerpo))
                    .andExpect(status().isCreated());
        }
        mockMvc.perform(post("/uad/noticias-anonimas").contentType(APPLICATION_JSON).header("X-Forwarded-For", "192.0.2.10").content(cuerpo))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists("Retry-After"))
                .andExpect(jsonPath("$.codigo").value("DEMASIADOS_ENVIOS"));
        // Otro origen no se ve afectado.
        mockMvc.perform(post("/uad/noticias-anonimas").contentType(APPLICATION_JSON).header("X-Forwarded-For", "192.0.2.11").content(cuerpo))
                .andExpect(status().isCreated());
        // Un token inválido en una ruta privada sigue dando 401.
        mockMvc.perform(get("/uad/contexto").header("Authorization", "Bearer token.invalido.x")).andExpect(status().isUnauthorized());
    }
}
