package co.edu.udea.casilda.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.lowagie.text.Document;
import com.lowagie.text.DocumentException;
import com.lowagie.text.Element;
import com.lowagie.text.Font;
import com.lowagie.text.FontFactory;
import com.lowagie.text.PageSize;
import com.lowagie.text.Paragraph;
import com.lowagie.text.pdf.PdfWriter;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.io.ByteArrayOutputStream;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * PDF del expediente de un caso de Psicología ya cerrado. Se genera en la misma petición (síncrono)
 * a partir de la misma respuesta de GET /alma/casos/{numeroCaso}, así el PDF y la pantalla no divergen.
 */
@Service
@RequiredArgsConstructor
public class ExpedientePdfPsicologiaService {
    private static final ZoneId BOGOTA = ZoneId.of("America/Bogota");
    private static final DateTimeFormatter FECHA_HORA =
            DateTimeFormatter.ofPattern("d 'de' MMMM 'de' yyyy, HH:mm", Locale.forLanguageTag("es-CO"));
    private static final Font TITULO = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 16);
    private static final Font SECCION = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 12);
    private static final Font ETIQUETA = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 10);
    private static final Font TEXTO = FontFactory.getFont(FontFactory.HELVETICA, 10);
    private static final Font PIE = FontFactory.getFont(FontFactory.HELVETICA_OBLIQUE, 8);

    private final CasoPsicologiaService casos;

    public byte[] generar(String numeroCaso, Authentication auth) {
        JsonNode caso = casos.expedienteParaPdf(numeroCaso, auth);
        ByteArrayOutputStream salida = new ByteArrayOutputStream();
        Document documento = new Document(PageSize.LETTER, 54, 54, 54, 54);
        try {
            PdfWriter.getInstance(documento, salida);
            documento.addTitle("Expediente " + caso.path("numeroCaso").asText());
            documento.addCreator("Casilda");
            documento.open();
            escribir(documento, caso, auth);
        } catch (DocumentException ex) {
            throw new IllegalStateException("No fue posible generar el PDF del caso", ex);
        } finally {
            if (documento.isOpen()) {
                documento.close();
            }
        }
        return salida.toByteArray();
    }

    private void escribir(Document documento, JsonNode caso, Authentication auth) throws DocumentException {
        Paragraph titulo = new Paragraph("Línea Alma. Expediente de Psicología", TITULO);
        titulo.setAlignment(Element.ALIGN_LEFT);
        documento.add(titulo);
        documento.add(new Paragraph("Caso " + caso.path("numeroCaso").asText(), SECCION));
        documento.add(new Paragraph("Documento confidencial. Contiene datos sensibles de una persona atendida.", PIE));

        seccion(documento, "Datos del caso");
        campo(documento, "Estado", caso.path("estado").asText());
        campo(documento, "Prioridad", caso.path("prioridad").asText());
        campo(documento, "Fecha de apertura", fecha(caso.path("fechaApertura")));
        campo(documento, "Profesional", texto(caso.path("profesional")));
        campo(documento, "Triaje de APH", texto(caso.path("triajeAph")));

        JsonNode persona = caso.path("persona");
        seccion(documento, "Persona");
        List<String> nombres = new ArrayList<>();
        for (String parte : List.of("primerNombre", "segundoNombre", "primerApellido", "segundoApellido")) {
            if (StringUtils.hasText(persona.path(parte).asText(null))) {
                nombres.add(persona.path(parte).asText().trim());
            }
        }
        campo(documento, "Nombre", String.join(" ", nombres));
        campo(documento, "Documento", (persona.path("tipoIdentificacion").asText("") + " "
                + persona.path("numeroIdentificacion").asText("")).trim());
        campo(documento, "Teléfono", texto(persona.path("telefonoPrincipal")));
        campo(documento, "Correo personal", texto(persona.path("correoPersonal")));
        campo(documento, "Correo institucional", texto(persona.path("correoInstitucional")));

        seccion(documento, "Atenciones de APH vinculadas");
        if (caso.path("atenciones").isEmpty()) {
            documento.add(new Paragraph("Sin atenciones vinculadas.", TEXTO));
        }
        for (JsonNode atencion : caso.path("atenciones")) {
            documento.add(new Paragraph(atencion.path("idAtencion").asText() + ". " + fecha(atencion.path("fechaCreacion"))
                    + ". Canal: " + texto(atencion.path("canalIngreso")) + ". Triaje: " + texto(atencion.path("triaje"))
                    + ". Estado: " + atencion.path("estado").asText(), TEXTO));
            if (atencion.hasNonNull("motivoConsulta")) {
                documento.add(new Paragraph("Motivo de consulta: " + atencion.path("motivoConsulta").asText(), TEXTO));
            }
        }

        seccion(documento, "Primer contacto");
        JsonNode riesgo = caso.path("valoracionRiesgo");
        campo(documento, "Riesgo valorado", texto(riesgo.path("nivel")));
        campo(documento, "Valoración", texto(riesgo.path("descripcion")));
        JsonNode consentimiento = caso.path("consentimiento");
        if (consentimiento.isObject()) {
            campo(documento, "Consentimiento", (consentimiento.path("otorgado").asBoolean(false) ? "Otorgado" : "No otorgado")
                    + ", medio " + texto(consentimiento.path("medio")));
        }
        List<String> dimensiones = new ArrayList<>();
        caso.path("dimensiones").forEach(d -> dimensiones.add(d.asText()));
        campo(documento, "Dimensiones", String.join(", ", dimensiones));
        JsonNode agresor = caso.path("presuntoAgresor");
        if (agresor.isObject()) {
            campo(documento, "Presunto agresor", (texto(agresor.path("nombres")) + " " + texto(agresor.path("apellidos"))).trim()
                    + ". Vínculo: " + texto(agresor.path("vinculo")));
            campo(documento, "Observaciones", texto(agresor.path("observaciones")));
        }
        campo(documento, "Acuerdos", texto(caso.path("acuerdos")));

        seccion(documento, "Seguimientos");
        if (caso.path("seguimientos").isEmpty()) {
            documento.add(new Paragraph("Sin seguimientos registrados.", TEXTO));
        }
        for (JsonNode seguimiento : caso.path("seguimientos")) {
            documento.add(new Paragraph("Seguimiento " + seguimiento.path("numeroSeguimiento").asInt() + ". "
                    + fecha(seguimiento.path("fecha")) + ". " + seguimiento.path("autor").asText(), ETIQUETA));
            documento.add(new Paragraph("Riesgo: " + texto(seguimiento.path("valoracionRiesgo")) + ". "
                    + (seguimiento.path("deseaContinuar").asBoolean()
                    ? "Continúa. Próximo control: " + fecha(seguimiento.path("proximoControl"))
                    : "La persona no continúa."), TEXTO));
            documento.add(new Paragraph(seguimiento.path("nota").asText(), TEXTO));
        }

        seccion(documento, "Notas");
        for (JsonNode nota : caso.path("notas")) {
            if ("SEGTO".equals(nota.path("tipoOrigen").asText())) {
                continue;
            }
            documento.add(new Paragraph(origen(nota.path("tipoOrigen").asText()) + ". " + fecha(nota.path("fechaRegistro"))
                    + ". " + nota.path("autor").asText(), ETIQUETA));
            documento.add(new Paragraph(nota.path("contenido").asText(), TEXTO));
        }

        JsonNode cierre = caso.path("cierre");
        seccion(documento, "Cierre");
        campo(documento, "Motivo", casos.etiquetaMotivo(cierre.path("motivo").asText()));
        campo(documento, "Observación", texto(cierre.path("observacion")));
        campo(documento, "Fecha", fecha(cierre.path("fecha")));
        campo(documento, "Cerrado por", texto(cierre.path("autor")));

        Paragraph pie = new Paragraph("Generado el " + FECHA_HORA.format(Instant.now().atZone(BOGOTA))
                + " por " + auth.getName() + ".", PIE);
        pie.setSpacingBefore(18);
        documento.add(pie);
    }

    private void seccion(Document documento, String titulo) throws DocumentException {
        Paragraph parrafo = new Paragraph(titulo, SECCION);
        parrafo.setSpacingBefore(14);
        parrafo.setSpacingAfter(4);
        documento.add(parrafo);
    }

    private void campo(Document documento, String etiqueta, String valor) throws DocumentException {
        Paragraph parrafo = new Paragraph();
        parrafo.add(new com.lowagie.text.Chunk(etiqueta + ": ", ETIQUETA));
        parrafo.add(new com.lowagie.text.Chunk(StringUtils.hasText(valor) ? valor : "Sin dato", TEXTO));
        documento.add(parrafo);
    }

    private String texto(JsonNode nodo) {
        return nodo == null || nodo.isMissingNode() || nodo.isNull() ? "" : nodo.asText();
    }

    private String fecha(JsonNode nodo) {
        if (nodo == null || !nodo.isTextual()) {
            return "Sin dato";
        }
        try {
            return FECHA_HORA.format(Instant.parse(nodo.asText()).atZone(BOGOTA));
        } catch (DateTimeParseException ex) {
            return nodo.asText();
        }
    }

    private String origen(String tipo) {
        return switch (tipo) {
            case "APH" -> "Nota de APH";
            case "PSICO" -> "Nota de Psicología";
            case "POST_CIERRE" -> "Contención post-cierre";
            default -> "Nota";
        };
    }
}
