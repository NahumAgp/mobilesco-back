package com.mobilesco.mobilesco_back.modules.insumo.domain.models;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.LocalDateTime;

import org.junit.jupiter.api.Test;

import com.mobilesco.mobilesco_back.modules.shared.application.exceptions.ValidationException;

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

    @Test
    void elCostoManualCuentaComoUltimaCompraYSeCotizaConEl() {
        LocalDateTime captura = LocalDateTime.of(2026, 12, 10, 13, 0);
        InsumoModel insumo = InsumoModel.builder()
                .costoCotizacion(105.0).costoPromedioCompras(100.0).costoUltimaCompra(105.0)
                .origenCostoCotizacion(CostoCotizacionCalculo.ORIGEN_COMPRAS).build();

        insumo.aplicarCostoManual(90.0, captura);

        assertEquals(90.0, insumo.getCostoCotizacion());
        assertEquals(90.0, insumo.getCostoUltimaCompra());
        assertEquals(100.0, insumo.getCostoPromedioCompras());
        assertEquals(captura, insumo.getFechaCostoCotizacion());
        assertEquals(CostoCotizacionCalculo.ORIGEN_MANUAL, insumo.getOrigenCostoCotizacion());
    }

    @Test
    void elCostoManualSeConservaSiNoLlegaUnaCompraPosterior() {
        LocalDateTime captura = LocalDateTime.of(2026, 12, 10, 13, 0);
        InsumoModel insumo = InsumoModel.builder().build();
        insumo.aplicarCostoManual(90.0, captura);

        insumo.aplicarCostoCalculado(new CostoCotizacionCalculo.Resultado(105.0, 100.0, 105.0, captura.minusDays(3)));

        assertEquals(90.0, insumo.getCostoCotizacion());
        assertEquals(CostoCotizacionCalculo.ORIGEN_MANUAL, insumo.getOrigenCostoCotizacion());
    }

    @Test
    void unaCompraRecibidaDespuesReemplazaElCostoManual() {
        LocalDateTime captura = LocalDateTime.of(2026, 12, 10, 13, 0);
        InsumoModel insumo = InsumoModel.builder().build();
        insumo.aplicarCostoManual(90.0, captura);

        insumo.aplicarCostoCalculado(new CostoCotizacionCalculo.Resultado(112.0, 100.0, 112.0, captura.plusDays(1)));

        assertEquals(112.0, insumo.getCostoCotizacion());
        assertEquals(CostoCotizacionCalculo.ORIGEN_COMPRAS, insumo.getOrigenCostoCotizacion());
    }

    @Test
    void noAceptaCostoManualEnConjuntosNiCostosNoPositivos() {
        assertThrows(ValidationException.class,
                () -> InsumoModel.builder().conjunto(true).build().aplicarCostoManual(10.0, LocalDateTime.now()));
        assertThrows(ValidationException.class,
                () -> InsumoModel.builder().build().aplicarCostoManual(0.0, LocalDateTime.now()));
    }
}
