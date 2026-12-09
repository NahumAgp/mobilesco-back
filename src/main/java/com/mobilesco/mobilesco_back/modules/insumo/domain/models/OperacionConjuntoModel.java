package com.mobilesco.mobilesco_back.modules.insumo.domain.models;

import jakarta.persistence.*;
import lombok.*;

import com.mobilesco.mobilesco_back.modules.operacion.domain.models.OperacionModel;
import com.mobilesco.mobilesco_back.modules.shared.application.costos.CostoDecimal;
import com.mobilesco.mobilesco_back.modules.shared.infrastructure.persistence.CostoDecimalConverter;

/** Mano de obra propia de un complemento fabricado (cortar, pegar, lijar, barnizar...). */
@Entity
@Table(name = "insumo_conjunto_operacion",
        uniqueConstraints = @UniqueConstraint(name = "uk_conjunto_operacion", columnNames = {"conjunto_id", "operacion_id"}))
@Getter @Setter @Builder @NoArgsConstructor @AllArgsConstructor
public class OperacionConjuntoModel {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(optional = false)
    @JoinColumn(name = "conjunto_id", nullable = false)
    private InsumoModel conjunto;
    @ManyToOne(optional = false)
    @JoinColumn(name = "operacion_id", nullable = false)
    private OperacionModel operacion;
    /** Veces que se repite la operacion por pieza. */
    @Column(nullable = false)
    private Double cantidad;
    /** Minutos por vez; vacio = tiempo estandar de la operacion. */
    @Convert(converter = CostoDecimalConverter.class)
    @Column(name = "tiempo_minutos", precision = 18, scale = 6)
    private Double tiempoMinutos;
    @Column(nullable = false)
    @Builder.Default
    private Integer orden = 1;

    public double getTiempoVigente() {
        if (tiempoMinutos != null) return tiempoMinutos;
        return operacion != null && operacion.getTiempoOperacion() != null ? operacion.getTiempoOperacion() : 0.0;
    }

    public double getCostoMinutoVigente() {
        return operacion != null && operacion.getCostoMinuto() != null ? operacion.getCostoMinuto() : 0.0;
    }

    public double getMinutosTotales() {
        return CostoDecimal.de(cantidad).multiply(CostoDecimal.de(getTiempoVigente())).doubleValue();
    }

    public double getImporte() {
        return CostoDecimal.de(getMinutosTotales()).multiply(CostoDecimal.de(getCostoMinutoVigente())).doubleValue();
    }
}
