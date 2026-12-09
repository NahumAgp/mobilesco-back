package com.mobilesco.mobilesco_back.modules.insumo.domain.models;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.time.LocalDateTime;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.mobilesco.mobilesco_back.modules.insumo.domain.models.CostoCotizacionCalculo.EntradaCompra;

class CostoCotizacionCalculoTest {

    private static final LocalDateTime HOY = LocalDateTime.of(2026, 12, 7, 12, 0);

    @Test
    void usaElPromedioPonderadoCuandoEsMayorOIgualALaUltimaCompra() {
        var resultado = CostoCotizacionCalculo.calcular(List.of(
                new EntradaCompra(1L, HOY.minusMonths(3), 10, 100),
                new EntradaCompra(2L, HOY.minusMonths(1), 30, 80)), HOY);

        // (10*100 + 30*80) / 40 = 85 >= 80
        assertEquals(85.0, resultado.promedio(), 0.000001);
        assertEquals(80.0, resultado.ultimoCosto(), 0.000001);
        assertEquals(85.0, resultado.costo(), 0.000001);
        assertEquals(HOY.minusMonths(1), resultado.fechaUltimaCompra());
    }

    @Test
    void usaLaUltimaCompraCuandoElPromedioEsMenor() {
        var resultado = CostoCotizacionCalculo.calcular(List.of(
                new EntradaCompra(1L, HOY.minusMonths(4), 90, 100),
                new EntradaCompra(2L, HOY.minusDays(2), 10, 130)), HOY);

        // (90*100 + 10*130) / 100 = 103 < 130
        assertEquals(103.0, resultado.promedio(), 0.000001);
        assertEquals(130.0, resultado.costo(), 0.000001);
    }

    @Test
    void soloPromediaLasComprasDeLosUltimos12Meses() {
        var resultado = CostoCotizacionCalculo.calcular(List.of(
                new EntradaCompra(1L, HOY.minusMonths(13), 1000, 10),
                new EntradaCompra(2L, HOY.minusMonths(2), 10, 50),
                new EntradaCompra(3L, HOY.minusMonths(1), 10, 40)), HOY);

        assertEquals(45.0, resultado.promedio(), 0.000001);
        assertEquals(45.0, resultado.costo(), 0.000001);
    }

    @Test
    void sinComprasEnElPeriodoPromediaTodas() {
        var resultado = CostoCotizacionCalculo.calcular(List.of(
                new EntradaCompra(1L, HOY.minusMonths(20), 10, 60),
                new EntradaCompra(2L, HOY.minusMonths(14), 30, 40)), HOY);

        assertEquals(45.0, resultado.promedio(), 0.000001);
        assertEquals(45.0, resultado.costo(), 0.000001);
        assertEquals(HOY.minusMonths(14), resultado.fechaUltimaCompra());
    }

    @Test
    void ignoraEntradasSinCantidadOCostoYDevuelveNullSinCompras() {
        assertNull(CostoCotizacionCalculo.calcular(List.of(), HOY));
        assertNull(CostoCotizacionCalculo.calcular(List.of(
                new EntradaCompra(1L, HOY, 0, 50),
                new EntradaCompra(2L, HOY, 5, 0)), HOY));
    }

    @Test
    void conLaMismaFechaLaUltimaCompraEsLaDeMayorId() {
        var resultado = CostoCotizacionCalculo.calcular(List.of(
                new EntradaCompra(7L, HOY.minusDays(1), 1, 20),
                new EntradaCompra(5L, HOY.minusDays(1), 1, 30)), HOY);

        assertEquals(20.0, resultado.ultimoCosto(), 0.000001);
        assertEquals(25.0, resultado.costo(), 0.000001);
    }
}
