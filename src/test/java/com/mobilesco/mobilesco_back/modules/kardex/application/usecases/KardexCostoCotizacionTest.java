package com.mobilesco.mobilesco_back.modules.kardex.application.usecases;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import com.mobilesco.mobilesco_back.modules.compra.infrastructure.out.persistence.repositories.CompraRepository;
import com.mobilesco.mobilesco_back.modules.compra.infrastructure.out.persistence.repositories.DetalleCompraRepository;
import com.mobilesco.mobilesco_back.modules.insumo.domain.models.CostoCotizacionCalculo;
import com.mobilesco.mobilesco_back.modules.insumo.domain.models.InsumoModel;
import com.mobilesco.mobilesco_back.modules.insumo.infrastructure.out.persistence.repositories.InsumoRepository;
import com.mobilesco.mobilesco_back.modules.kardex.domain.models.MovimientoInsumoModel;
import com.mobilesco.mobilesco_back.modules.kardex.infrastructure.out.persistence.repositories.KardexRepository;
import com.mobilesco.mobilesco_back.modules.unidadmedida.domain.models.UnidadMedidaModel;

class KardexCostoCotizacionTest {

    private final KardexRepository kardexRepository = mock(KardexRepository.class);
    private final InsumoRepository insumoRepository = mock(InsumoRepository.class);
    private final KardexService service = new KardexService(kardexRepository, insumoRepository,
            mock(CompraRepository.class), mock(DetalleCompraRepository.class));

    private InsumoModel insumo() {
        UnidadMedidaModel unidad = new UnidadMedidaModel();
        unidad.setSimbolo("pz");
        return InsumoModel.builder().id(4L).nombre("Tornillo").unidadMedida(unidad)
                .costoCotizacion(5.0).origenCostoCotizacion(CostoCotizacionCalculo.ORIGEN_INICIAL).build();
    }

    private MovimientoInsumoModel compra(long id, LocalDateTime fecha, double cantidad, double costo) {
        return MovimientoInsumoModel.builder().id(id).fecha(fecha).tipo("ENTRADA").concepto("COMPRA")
                .cantidad(cantidad).costoUnitario(costo).build();
    }

    @Test
    void cadaEntradaPorCompraRecalculaElCostoDeCotizacion() {
        InsumoModel insumo = insumo();
        LocalDateTime ayer = LocalDateTime.now().minusDays(1);
        when(insumoRepository.findById(4L)).thenReturn(Optional.of(insumo));
        when(kardexRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(kardexRepository.findEntradasCompra(4L)).thenReturn(List.of(
                compra(1L, ayer.minusMonths(2), 100, 6.0),
                compra(2L, ayer, 100, 8.0)));

        service.registrarEntradaCompra(4L, 100.0, 8.0, "CMP-1", 1L, "Entrada", 100.0, 200.0, null, null, null);

        assertEquals(8.0, insumo.getCostoCotizacion(), 0.000001);
        assertEquals(7.0, insumo.getCostoPromedioCompras(), 0.000001);
        assertEquals(CostoCotizacionCalculo.ORIGEN_COMPRAS, insumo.getOrigenCostoCotizacion());
        verify(insumoRepository).save(insumo);
    }

    @Test
    void sinEntradasPorCompraConservaElCostoInicial() {
        InsumoModel insumo = insumo();
        when(kardexRepository.findEntradasCompra(4L)).thenReturn(List.of());

        service.recalcularCostoCotizacion(insumo);

        assertEquals(5.0, insumo.getCostoCotizacion(), 0.000001);
        assertEquals(CostoCotizacionCalculo.ORIGEN_INICIAL, insumo.getOrigenCostoCotizacion());
        verify(insumoRepository, never()).save(any());
    }
}
