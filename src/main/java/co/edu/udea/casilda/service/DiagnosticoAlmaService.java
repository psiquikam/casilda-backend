package co.edu.udea.casilda.service;

import co.edu.udea.casilda.model.entity.DiagnosticoAlma;
import co.edu.udea.casilda.repository.DiagnosticoAlmaRepository;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Búsqueda de diagnósticos CIE-10 para la evaluación de Psicología. */
@Service
@RequiredArgsConstructor
public class DiagnosticoAlmaService {
    private static final int LIMITE_POR_DEFECTO = 20;
    private static final int LIMITE_MAXIMO = 50;

    private final DiagnosticoAlmaRepository diagnosticos;
    private final AtencionAlmaService atencionService;

    /** Busca por código o por nombre. Con menos de dos caracteres no busca: saldría medio catálogo. */
    @Transactional(readOnly = true)
    public List<DiagnosticoAlma> buscar(String q, Integer limite, Authentication auth) {
        atencionService.verificarRol(auth, RolesAlma.LECTURA_PSICOLOGIA);
        String texto = q == null ? "" : q.trim();
        if (texto.length() < 2) {
            return List.of();
        }
        int tope = limite == null ? LIMITE_POR_DEFECTO : Math.max(1, Math.min(LIMITE_MAXIMO, limite));
        return diagnosticos.buscar(texto, tope);
    }
}
