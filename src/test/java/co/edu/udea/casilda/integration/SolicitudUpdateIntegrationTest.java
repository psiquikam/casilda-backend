package co.edu.udea.casilda.integration;

import co.edu.udea.casilda.model.entity.SolicitudAtencion;
import co.edu.udea.casilda.repository.SolicitudAtencionRepository;
import co.edu.udea.casilda.repository.CitaRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class SolicitudUpdateIntegrationTest extends IntegrationTestBase {

    @Autowired
    private SolicitudAtencionRepository solicitudes;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private CitaRepository citas;

    @Test
    @Transactional
    void ordenaCitasPendientesYHistorialAntesDePaginar() {
        jdbc.update("""
                INSERT INTO estadocita (id, nombre) VALUES
                (1, 'Programada'), (2, 'Cancelada'), (3, 'Reprogramada'),
                (4, 'Atendida'), (5, 'Inasistencia') ON CONFLICT (id) DO NOTHING
                """);
        jdbc.update("UPDATE cita SET idestadocita = 2, fecha = '1900-01-01'");
        jdbc.update("""
                INSERT INTO cita (id, idsolicitudatencion, idestadocita, fecha)
                VALUES (501, 100, 1, '2026-03-01'), (502, 100, 3, '2026-02-01'),
                       (503, 100, 2, '2026-01-01'), (504, 100, 5, '2026-04-01'),
                       (505, 100, 4, '2026-01-01'), (506, 100, 4, '2026-05-01')
                """);
        assertEquals(List.of(502L, 501L), idsCitas(0));
        assertEquals(List.of(506L, 504L), idsCitas(1));
        assertEquals(List.of(505L, 503L), idsCitas(2));
    }

    private List<Long> idsCitas(int page) {
        return citas.findParaTabla(null, null, List.of(1, 3), PageRequest.of(page, 2))
                .map(cita -> cita.getId()).getContent();
    }

    @Test
    @Transactional
    void ordenaRepartoAntesDePaginar() {
        jdbc.update("UPDATE solicitudatencion SET idestadosolicitud = 2, fechacreacion = '1900-01-01' WHERE id <> 100");
        jdbc.update("DELETE FROM asignacion WHERE idsolicitudatencion = 100");
        jdbc.update("UPDATE solicitudatencion SET idestadosolicitud = 1, fechacreacion = '2026-01-01' WHERE id = 100");
        jdbc.update("""
                INSERT INTO solicitudatencion (id, idsolicitante, idtiposolicitud, idestadosolicitud, fechacreacion)
                VALUES (101, 100, 1, 2, '2026-04-01'),
                       (102, 100, 1, 1, '2026-03-01'),
                       (103, 100, 1, 2, '2026-02-01'),
                       (104, 100, 1, 1, '2026-03-01'),
                       (105, 100, 1, 1, NULL)
                """);
        jdbc.update("""
                INSERT INTO asignacion (idsolicitudatencion, idgrupoprofesional, idtipoasignacion, idtiposervicio)
                VALUES (101, 1, 1, 2), (103, 1, 1, 2)
                """);

        assertEquals(List.of(104L, 102L), idsReparto(0));
        assertEquals(List.of(100L, 105L), idsReparto(1));
        assertEquals(List.of(101L, 103L), idsReparto(2));
    }

    private List<Long> idsReparto(int page) {
        return solicitudes.findParaReparto(null, 1, PageRequest.of(page, 2))
                .map(SolicitudAtencion::getId).getContent();
    }

    @Test
    void updatesExistingSeededSolicitud() throws Exception {
        String token = login("admin@udea.edu.co");

        mockMvc.perform(put("/solicitudes/acompanamiento/100")
                        .header("Authorization", "Bearer " + token)
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {
                                  "primerNombre":"Ana María",
                                  "primerApellido":"Gómez López",
                                  "tipoDocumentoId":1,
                                  "numeroDocumento":"100000001",
                                  "identidadGeneroId":1,
                                  "correos":[{"correo":"ana.updated@example.edu.co","tipoId":1}],
                                  "telefonos":[{"telefono":"3111111111","tipoId":1}],
                                  "observacionesTelefono":"Actualizada",
                                  "observacionesCorreo":"Actualizada",
                                  "medioSolicitudId":1,
                                  "descripcionHechos":"Descripción actualizada"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(100))
                .andExpect(jsonPath("$.primerNombre").value("Ana María"))
                .andExpect(jsonPath("$.primerApellido").value("Gómez López"))
                .andExpect(jsonPath("$.observacionesTelefono").value("Actualizada"));
    }

    @Test
    void returnsNotFoundWhenUpdatingUnknownSolicitud() throws Exception {
        mockMvc.perform(put("/solicitudes/acompanamiento/999999")
                        .header("Authorization", bearer("admin@udea.edu.co"))
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {
                                  "primerNombre":"Ana",
                                  "correos":[{"correo":"ana@example.edu.co","tipoId":1}],
                                  "telefonos":[{"telefono":"3111111111","tipoId":1}],
                                  "descripcionHechos":"Hechos"
                                }
                                """))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message", containsString("999999")));
    }

    @Test
    void rejectsUpdateWithoutDescriptionEmailsOrPhones() throws Exception {
        mockMvc.perform(put("/solicitudes/acompanamiento/100")
                        .header("Authorization", bearer("admin@udea.edu.co"))
                        .contentType(APPLICATION_JSON)
                        .content("{\"descripcionHechos\":\"   \",\"correos\":[],\"telefonos\":[]}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.validationErrors.descripcionHechos").exists())
                .andExpect(jsonPath("$.validationErrors.correos").exists())
                .andExpect(jsonPath("$.validationErrors.telefonos").exists());
    }

    @Test
    void rejectsIncompleteReparto() throws Exception {
        mockMvc.perform(post("/solicitudes/acompanamiento/100/asignar")
                        .header("Authorization", bearer("admin@udea.edu.co"))
                        .contentType(APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.validationErrors.grupoProfesionalId").exists())
                .andExpect(jsonPath("$.validationErrors.idTipoAsignacion").exists())
                .andExpect(jsonPath("$.validationErrors.idTipoServicio").exists())
                .andExpect(jsonPath("$.validationErrors.observaciones").exists())
                .andExpect(jsonPath("$.validationErrors.fechaReparto").exists());
    }

    @Test
    void rejectsCreateWithoutDescriptionEmailsOrPhones() throws Exception {
        mockMvc.perform(post("/solicitudes/acompanamiento")
                        .header("Authorization", bearer("admin@udea.edu.co"))
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {
                                  "tipoSolicitudId":1,
                                  "medioSolicitudId":1,
                                  "datosSolicitante":{
                                    "primerNombre":"Ana","primerApellido":"Pérez",
                                    "tipoDocumentoId":1,"numeroDocumento":"12345678",
                                    "identidadGeneroId":1,"correos":[],"telefonos":[]
                                  }
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.validationErrors.descripcionHechos").exists())
                .andExpect(jsonPath("$.validationErrors['datosSolicitante.correos']").exists())
                .andExpect(jsonPath("$.validationErrors['datosSolicitante.telefonos']").exists());
    }

    @Test
    void persistsNewFieldsAndAggressorWithoutCaso() throws Exception {
        String body = """
                {
                  "primerNombre":"Ana",
                  "correos":[{"correo":"ana@example.edu.co","tipoId":1}],
                  "telefonos":[{"telefono":"3111111111","tipoId":1}],
                  "vinculoUniversidadId":1,
                  "descripcionHechos":"Hechos ocurridos",
                  "lugarOcurrencia":"Bloque 5",
                  "agresorNombre":"Pedro Pérez",
                  "agresorVinculoUdeaId":1,
                  "agresorOtroVinculoUdea":"No aplica",
                  "agresorCorreo":"pedro@example.com"
                }
                """;
        mockMvc.perform(put("/solicitudes/acompanamiento/100")
                        .header("Authorization", bearer("admin@udea.edu.co"))
                        .contentType(APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.codigo").value("SOL-100"))
                .andExpect(jsonPath("$.descripcionHechos").value("Hechos ocurridos"))
                .andExpect(jsonPath("$.lugarOcurrencia").value("Bloque 5"))
                .andExpect(jsonPath("$.vinculoUniversidadId").value(1))
                .andExpect(jsonPath("$.agresorNombre").value("Pedro Pérez"))
                .andExpect(jsonPath("$.agresorVinculoUdeaId").value(1))
                .andExpect(jsonPath("$.agresorOtroVinculoUdea").doesNotExist());

        mockMvc.perform(get("/solicitudes/acompanamiento/100")
                        .header("Authorization", bearer("admin@udea.edu.co")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.agresorCorreo").value("pedro@example.com"))
                .andExpect(jsonPath("$.lugarOcurrencia").value("Bloque 5"));
    }

    private String reparto(int grupo, int tipoAsignacion, String obs) {
        return "{\"grupoProfesionalId\":" + grupo + ",\"idTipoAsignacion\":" + tipoAsignacion
                + ",\"idTipoServicio\":1,\"fechaReparto\":\"2026-11-03\",\"observaciones\":\"" + obs + "\"}";
    }

    @Test
    void repartoPersistsFieldsAndLatestOneIsCurrent() throws Exception {
        mockMvc.perform(post("/solicitudes/acompanamiento/100/asignar")
                        .header("Authorization", bearer("admin@udea.edu.co"))
                        .contentType(APPLICATION_JSON)
                        .content(reparto(1, 1, "Primero")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.idEstadoSolicitud").value(2))
                .andExpect(jsonPath("$.grupoProfesionalId").value(1))
                .andExpect(jsonPath("$.tipoAsignacionId").value(1))
                .andExpect(jsonPath("$.tipoServicioId").value(1))
                .andExpect(jsonPath("$.fechaReparto").value("2026-11-03"))
                .andExpect(jsonPath("$.fechaHoraReparto").isNotEmpty())
                .andExpect(jsonPath("$.observacionesReparto").value("Primero"));

        mockMvc.perform(post("/solicitudes/acompanamiento/100/asignar")
                        .header("Authorization", bearer("admin@udea.edu.co"))
                        .contentType(APPLICATION_JSON)
                        .content(reparto(2, 2, "Segundo")))
                .andExpect(status().isOk());

        mockMvc.perform(get("/solicitudes/acompanamiento/100")
                        .header("Authorization", bearer("admin@udea.edu.co")))
                .andExpect(jsonPath("$.grupoProfesionalId").value(2))
                .andExpect(jsonPath("$.observacionesReparto").value("Segundo"));
    }

    @Test
    void repartoRejectsInactiveGroupAndUnknownCatalogs() throws Exception {
        mockMvc.perform(post("/solicitudes/acompanamiento/100/asignar")
                        .header("Authorization", bearer("admin@udea.edu.co"))
                        .contentType(APPLICATION_JSON)
                        .content(reparto(3, 1, "x")))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post("/solicitudes/acompanamiento/100/asignar")
                        .header("Authorization", bearer("admin@udea.edu.co"))
                        .contentType(APPLICATION_JSON)
                        .content(reparto(1, 99, "x")))
                .andExpect(status().isNotFound());
    }

    @Test
    void groupsEndpointListsOnlyActive() throws Exception {
        mockMvc.perform(get("/solicitudes/grupos-profesionales")
                        .header("Authorization", bearer("admin@udea.edu.co")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(3))
                .andExpect(jsonPath("$[0].activo").value(true))
                .andExpect(jsonPath("$[0].idTipoServicio").value(2))
                .andExpect(jsonPath("$[1].idTipoServicio").value(2))
                .andExpect(jsonPath("$[2].idTipoServicio").value(5));
    }
}
