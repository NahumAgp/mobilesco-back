package com.mobilesco.mobilesco_back.modules.insumo.domain.models;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.time.LocalDateTime;

import org.junit.jupiter.api.Test;

class InsumoModelCostosTest {

    @Test
    void aplicaElCostoCalculadoConSuOrigenYFechaDeUltimaCompra() {
        LocalDateTime compra = LocalDateTime.of(2026, 11, 20, 10, 0);
        InsumoModel insumo = InsumoModel.builder()
                .costoCotizacion(80.0).origenCostoCotizacion(CostoCotizacionCalculo.ORIGEN_INICIAL).build();

        insumo.aplicarCostoCalculado(new CostoCotizacionCalculo.Resultado(105.0, 100.0, 105.0, compra));

        assertEquals(105.0, insumo.getCostoCotizacion());
        assertEquals(100.0, insumo.getCostoPromedioCompras());
        assertEquals(105.0, insumo.getCostoUltimaCompra());
        assertEquals(compra, insumo.getFechaCostoCotizacion());
        assertEquals(CostoCotizacionCalculo.ORIGEN_COMPRAS, insumo.getOrigenCostoCotizacion());
    }

    @Test
    void sinComprasConservaElCostoInicial() {
        InsumoModel insumo = InsumoModel.builder()
                .costoCotizacion(80.0).origenCostoCotizacion(CostoCotizacionCalculo.ORIGEN_INICIAL).build();

        insumo.aplicarCostoCalculado(null);

        assertEquals(80.0, insumo.getCostoCotizacion());
        assertEquals(CostoCotizacionCalculo.ORIGEN_INICIAL, insumo.getOrigenCostoCotizacion());
    }

    @Test
    void losConjuntosNoGuardanCostoPropio() {
        InsumoModel conjunto = InsumoModel.builder().conjunto(true).build();

        conjunto.aplicarCostoCalculado(new CostoCotizacionCalculo.Resultado(10.0, 10.0, 10.0, LocalDateTime.now()));

        assertNull(conjunto.getCostoPromedioCompras());
        assertNull(conjunto.getOrigenCostoCotizacion());
    }
}
