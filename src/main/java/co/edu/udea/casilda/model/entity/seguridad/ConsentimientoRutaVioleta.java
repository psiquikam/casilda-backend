package co.edu.udea.casilda.model.entity.seguridad;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

/** Lectura del consentimiento informado para activar la Ruta Violeta (RF-SPB-025..027). */
@Embeddable
@Getter
@Setter
@NoArgsConstructor
public class ConsentimientoRutaVioleta {

    @Column(name = "lecturaconsentimiento", nullable = false)
    private boolean lecturaConsentimiento;

    @Column(name = "autorizaactivacionruta", nullable = false)
    private boolean autorizaActivacionRuta;

    @Column(name = "fechahoraconsentimiento")
    private Instant fechaHora;

    @Column(name = "funcionariolecturaconsentimiento", length = 255)
    private String funcionarioLectura;
}
