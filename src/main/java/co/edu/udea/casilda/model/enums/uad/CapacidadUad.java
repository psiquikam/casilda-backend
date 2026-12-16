package co.edu.udea.casilda.model.enums.uad;

/**
 * Capacidades del usuario en el módulo UAD.
 *
 * <p>Contrato: {@code docs/contratos/uad/openapi-uad.yaml} del frontend.</p>
 */
public enum CapacidadUad {
    VER_NDI,
    VER_NDA,
    EVALUAR_NOTICIA,
    VER_CASOS,
    GESTIONAR_CASO,
    /** ADMIN y coordinación: lectura de todo el módulo sin filtro de competencia (P2, 2026-12-15). Solo la recibe la coordinación en el contexto. */
    LECTURA_GLOBAL
}
