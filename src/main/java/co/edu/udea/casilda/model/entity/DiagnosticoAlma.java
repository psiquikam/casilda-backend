package co.edu.udea.casilda.model.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Diagnóstico del catálogo CIE-10 que usa la evaluación de Psicología en Línea Alma. */
@Entity
@Table(name = "diagnosticoalma")
@Getter
@Setter
@NoArgsConstructor
public class DiagnosticoAlma {
    @Id
    @Column(length = 10)
    private String codigo;

    @Column(nullable = false, length = 300)
    private String nombre;

    @Column(nullable = false)
    private Boolean activo;
}
