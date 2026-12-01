package co.edu.udea.casilda.controller;

import co.edu.udea.casilda.exception.GlobalExceptionHandler;
import co.edu.udea.casilda.service.CasoService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.validation.Errors;
import org.springframework.validation.Validator;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class CasoControllerTest {
    private static final String JSON = "{}";
    private CasoService service;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        Validator noValidation = new Validator() {
            public boolean supports(Class<?> type) { return true; }
            public void validate(Object target, Errors errors) { }
        };
        service = mock(CasoService.class);
        mvc = MockMvcBuilders.standaloneSetup(new CasoController(service))
                .setControllerAdvice(new GlobalExceptionHandler())
                .setValidator(noValidation)
                .build();
    }

    @Test
    void listarCasosPaginados() throws Exception {
        mvc.perform(get("/casos/paginado")).andExpect(status().isOk());
    }

    @Test
    void registrarDatosPersonaConCasoExistente() throws Exception {
        mvc.perform(post("/casos/pestana/0").contentType("application/json").content("{\"idCaso\":123}"))
                .andExpect(status().isCreated());
        verify(service).registrarPestanaDatosPersona(argThat(request -> Long.valueOf(123).equals(request.getIdCaso())));
    }

    @Test
    void registrarDatosPersonaSinCasoEsRechazado() throws Exception {
        mvc.perform(post("/casos/pestana/0").contentType("application/json").content(JSON))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("El caso se crea al registrar la primera atención con consentimiento."));
        verifyNoInteractions(service);
    }

    @Test
    void registrarDatosComplementarios() throws Exception {
        mvc.perform(post("/casos/pestana/1").contentType("application/json").content(JSON)).andExpect(status().isOk());
    }

    @Test
    void registrarDocumentacion() throws Exception {
        mvc.perform(post("/casos/pestana/2").contentType("application/json").content(JSON)).andExpect(status().isOk());
    }

    @Test
    void registrarVbg() throws Exception {
        mvc.perform(post("/casos/pestana/3").contentType("application/json").content(JSON)).andExpect(status().isOk());
    }

    @Test
    void registrarPresuntoAgresor() throws Exception {
        mvc.perform(post("/casos/pestana/4").contentType("application/json").content(JSON)).andExpect(status().isOk());
    }
}
