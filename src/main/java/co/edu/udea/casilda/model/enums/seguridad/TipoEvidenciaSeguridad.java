package co.edu.udea.casilda.model.enums.seguridad;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/** Tipos de evidencia que reporta quien registra la actuación. */
@Getter
@RequiredArgsConstructor
public enum TipoEvidenciaSeguridad implements CatalogoSeguridad {
    FOTOGRAFIAS("Fotografías"),
    VIDEOS("Videos o grabaciones"),
    REGISTRO_LLAMADAS("Registro de llamadas"),
    MENSAJES("Mensajes de texto o WhatsApp"),
    CORREOS("Correos electrónicos"),
    TESTIMONIOS("Testimonio o información suministrada por testigos"),
    OTRO_SOPORTE("Otro tipo de soporte");

    private final String nombre;
}
