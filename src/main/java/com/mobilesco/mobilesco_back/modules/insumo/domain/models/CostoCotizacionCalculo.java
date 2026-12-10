package com.mobilesco.mobilesco_back.modules.insumo.domain.models;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;

/**
 * Regla del costo de cotización de un insumo: el promedio ponderado por cantidad de
 * las entradas por compra de los últimos 12 meses (si no hay en ese periodo, de todas),
 * siempre que no sea menor al costo de la última compra; si lo es, se usa la última compra.
 * Las entradas ya vienen en unidad de consumo (precio entre factor de conversión).
 */
public final class CostoCotizacionCalculo {

    public static final int MESES_PROMEDIO = 12;
    public static final String ORIGEN_COMPRAS = "COMPRAS";
    public static final String ORIGEN_INICIAL = "INICIAL";
    /** Capturado a mano como precio de la ultima compra; lo reemplaza la siguiente compra recibida. */
    public static final String ORIGEN_MANUAL = "MANUAL";

    private CostoCotizacionCalculo() {
    }

    public record EntradaCompra(Long id, LocalDateTime fecha, double cantidad, double costoUnitario) {
        boolean valida() {
            return fecha != null && Double.isFinite(cantidad) && cantidad > 0
                    && Double.isFinite(costoUnitario) && costoUnitario > 0;
        }
    }

    public record Resultado(double costo, double promedio, double ultimoCosto, LocalDateTime fechaUltimaCompra) {
    }

    /** Devuelve null cuando el insumo no tiene entradas por compra con cantidad y costo. */
    public static Resultado calcular(List<EntradaCompra> entradas, LocalDateTime ahora) {
        List<EntradaCompra> validas = entradas == null ? List.of()
                : entradas.stream().filter(EntradaCompra::valida).toList();
        if (validas.isEmpty()) return null;

        EntradaCompra ultima = validas.stream()
                .max(Comparator.comparing(EntradaCompra::fecha)
                        .thenComparing(e -> e.id() == null ? Long.MIN_VALUE : e.id()))
                .orElseThrow();

        LocalDateTime desde = ahora.minusMonths(MESES_PROMEDIO);
        List<EntradaCompra> periodo = validas.stream().filter(e -> !e.fecha().isBefore(desde)).toList();
        if (periodo.isEmpty()) periodo = validas;

        BigDecimal importe = BigDecimal.ZERO;
        BigDecimal cantidad = BigDecimal.ZERO;
        for (EntradaCompra entrada : periodo) {
            BigDecimal piezas = BigDecimal.valueOf(entrada.cantidad());
            importe = importe.add(piezas.multiply(BigDecimal.valueOf(entrada.costoUnitario())));
            cantidad = cantidad.add(piezas);
        }
        double promedio = importe.divide(cantidad, 6, RoundingMode.HALF_UP).doubleValue();
        double ultimoCosto = BigDecimal.valueOf(ultima.costoUnitario()).setScale(6, RoundingMode.HALF_UP).doubleValue();
        return new Resultado(Math.max(promedio, ultimoCosto), promedio, ultimoCosto, ultima.fecha());
    }
}
