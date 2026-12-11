package co.edu.udea.casilda.model.enums.seguridad;

/**
 * Catálogo fijo de SPyB. El código ({@code name()}) es el valor que viaja en la API y se guarda como texto;
 * el nombre es la etiqueta legible que se devuelve junto al código.
 */
public interface CatalogoSeguridad {

    String name();

    String getNombre();
}
