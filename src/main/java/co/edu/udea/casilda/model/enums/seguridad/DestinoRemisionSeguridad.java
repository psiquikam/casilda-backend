package co.edu.udea.casilda.model.enums.seguridad;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/** A dónde remite Seguridad una actuación. Los externos solo quedan registrados. */
@Getter
@RequiredArgsConstructor
public enum DestinoRemisionSeguridad implements CatalogoSeguridad {
    EQUIPO_ATENCION("Equipo de Atención"),
    LINEA_ALMA("Línea Alma"),
    UAD("Unidad de Asuntos Disciplinarios"),
    FISCALIA("Fiscalía General de la Nación"),
    POLICIA("Policía Nacional"),
    OTRO_EXTERNO("Otra entidad externa");

    private final String nombre;

    public boolean esExterno() {
        return this == FISCALIA || this == POLICIA || this == OTRO_EXTERNO;
    }
}
