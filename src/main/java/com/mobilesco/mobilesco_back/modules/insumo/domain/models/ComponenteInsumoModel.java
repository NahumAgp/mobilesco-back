package com.mobilesco.mobilesco_back.modules.insumo.domain.models;

import jakarta.persistence.*;
import lombok.*;

@Entity
@Table(name = "insumo_componente", uniqueConstraints = @UniqueConstraint(columnNames = {"conjunto_id", "insumo_id"}))
@Getter @Setter @Builder @NoArgsConstructor @AllArgsConstructor
public class ComponenteInsumoModel {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(optional = false)
    @JoinColumn(name = "conjunto_id", nullable = false)
    private InsumoModel conjunto;
    @ManyToOne(optional = false)
    @JoinColumn(name = "insumo_id", nullable = false)
    private InsumoModel insumo;
    /** Cantidad efectiva del insumo por pieza del conjunto (ya con rendimiento y merma). */
    @Column(nullable = false)
    private Double cantidad;
    /** Lo que se usa de material, en unidad del insumo (p. ej. 2 capas de hoja). Opcional. */
    @Column(name = "consumo")
    private Double consumo;
    /** Piezas que salen de ese consumo (p. ej. 32 asientos por hoja). Opcional. */
    @Column(name = "rendimiento")
    private Double rendimiento;
    @Column(name = "merma_porcentaje")
    private Double mermaPorcentaje;

    /** consumo / rendimiento x (1 + merma). Sin rendimiento, el consumo es la cantidad por pieza. */
    public static double cantidadEfectiva(double consumo, Double rendimiento, Double mermaPorcentaje) {
        double base = rendimiento == null ? consumo : consumo / rendimiento;
        double merma = mermaPorcentaje == null ? 0 : mermaPorcentaje;
        return base * (1 + merma / 100);
    }
}
