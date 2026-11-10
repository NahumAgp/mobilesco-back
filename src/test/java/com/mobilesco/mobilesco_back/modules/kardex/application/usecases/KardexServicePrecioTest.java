package com.mobilesco.mobilesco_back.modules.kardex.application.usecases;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.mobilesco.mobilesco_back.modules.compra.domain.models.CompraModel;
import com.mobilesco.mobilesco_back.modules.compra.domain.models.DetalleCompraModel;
import com.mobilesco.mobilesco_back.modules.compra.infrastructure.out.persistence.repositories.CompraRepository;
import com.mobilesco.mobilesco_back.modules.compra.infrastructure.out.persistence.repositories.DetalleCompraRepository;
import com.mobilesco.mobilesco_back.modules.insumo.infrastructure.out.persistence.repositories.InsumoRepository;
import com.mobilesco.mobilesco_back.modules.kardex.domain.models.MovimientoInsumoModel;
import com.mobilesco.mobilesco_back.modules.kardex.infrastructure.out.persistence.repositories.KardexRepository;

class KardexServicePrecioTest {

    @Test
    void combinaComprasYEntradasConPrecioEnOrdenCronologico() {
        KardexRepository kardexRepository = mock(KardexRepository.class);
        InsumoRepository insumoRepository = mock(InsumoRepository.class);
        CompraRepository compraRepository = mock(CompraRepository.class);
        DetalleCompraRepository detalleCompraRepository = mock(DetalleCompraRepository.class);
        KardexService service = new KardexService(kardexRepository, insumoRepository, compraRepository, detalleCompraRepository);

        when(insumoRepository.existsById(8L)).thenReturn(true);
        when(detalleCompraRepository.findHistorialPreciosPorInsumo(8L)).thenReturn(List.of(
                DetalleCompraModel.builder()
                        .compra(CompraModel.builder().folio("CMP-8").fechaCompra(LocalDate.of(2026, 11, 8)).build())
                        .precioUnitario(50.0).factorConversion(2.0).build()));
        when(kardexRepository.findEntradasConPrecioPropio(8L)).thenReturn(List.of(
                MovimientoInsumoModel.builder()
                        .fecha(LocalDateTime.of(2026, 10, 1, 12, 0))
                        .concepto("ENTRADA_MANUAL").costoUnitario(30.0).build()));

        var prices = service.obtenerHistorialPrecios(8L);

        assertEquals(2, prices.size());
        assertEquals(30.0, prices.get(0).precio());
        assertEquals(25.0, prices.get(1).precio());
        assertEquals("CMP-8", prices.get(1).referencia());
    }
}
