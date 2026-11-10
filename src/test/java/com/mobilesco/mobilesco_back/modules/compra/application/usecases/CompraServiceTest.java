package com.mobilesco.mobilesco_back.modules.compra.application.usecases;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Optional;
import java.util.List;
import java.time.LocalDate;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageRequest;

import com.mobilesco.mobilesco_back.modules.compra.domain.models.CompraModel;
import com.mobilesco.mobilesco_back.modules.compra.domain.models.DetalleCompraModel;
import com.mobilesco.mobilesco_back.modules.insumo.domain.models.InsumoModel;
import com.mobilesco.mobilesco_back.modules.unidadmedida.domain.models.UnidadMedidaModel;
import com.mobilesco.mobilesco_back.modules.compra.infrastructure.out.persistence.repositories.CompraRepository;
import com.mobilesco.mobilesco_back.modules.compra.infrastructure.out.persistence.repositories.CuentaPorPagarRepository;
import com.mobilesco.mobilesco_back.modules.compra.infrastructure.out.persistence.repositories.DetalleCompraRepository;
import com.mobilesco.mobilesco_back.modules.insumo.infrastructure.out.persistence.repositories.InsumoRepository;
import com.mobilesco.mobilesco_back.modules.kardex.application.usecases.KardexService;
import com.mobilesco.mobilesco_back.modules.proveedor.infrastructure.out.persistence.repositories.ProveedorRepository;
import com.mobilesco.mobilesco_back.modules.shared.application.exceptions.ValidationException;

class CompraServiceTest {

    private CompraRepository compraRepository;
    private DetalleCompraRepository detalleCompraRepository;
    private CompraService service;

    @BeforeEach
    void setUp() {
        compraRepository = mock(CompraRepository.class);
        ProveedorRepository proveedorRepository = mock(ProveedorRepository.class);
        InsumoRepository insumoRepository = mock(InsumoRepository.class);
        detalleCompraRepository = mock(DetalleCompraRepository.class);
        CuentaPorPagarRepository cuentaPorPagarRepository = mock(CuentaPorPagarRepository.class);
        DetalleCompraService detalleCompraService = mock(DetalleCompraService.class);
        KardexService kardexService = mock(KardexService.class);

        service = new CompraService(
                compraRepository,
                proveedorRepository,
                insumoRepository,
                detalleCompraRepository,
                cuentaPorPagarRepository,
                detalleCompraService,
                kardexService,
                mock(ComprobanteCompraService.class),
                mock(CompraAutorNombreService.class));
    }

    @Test
    void eliminarDesactivaCompraPendiente() {
        CompraModel compra = CompraModel.builder()
                .id(10L)
                .folio("CMP-10")
                .estado("PENDIENTE")
                .activo(true)
                .build();
        when(compraRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(compra));

        service.eliminar(10L);

        assertFalse(compra.getActivo());
        verify(compraRepository).save(compra);
    }

    @Test
    void eliminarNoPermiteCompraConMovimientoRecibido() {
        CompraModel compra = CompraModel.builder()
                .id(11L)
                .estado("RECIBIDA")
                .activo(true)
                .build();
        when(compraRepository.findByIdForUpdate(11L)).thenReturn(Optional.of(compra));

        assertThrows(ValidationException.class, () -> service.eliminar(11L));
        verify(compraRepository, never()).save(compra);
    }

    @Test
    void preciosAnterioresConservanElUltimoPrecioDeCadaInsumo() {
        InsumoModel insumo = InsumoModel.builder().id(8L).nombre("Tela exterior").build();
        UnidadMedidaModel unidad = new UnidadMedidaModel();
        unidad.setSimbolo("m");
        DetalleCompraModel reciente = DetalleCompraModel.builder()
                .insumo(insumo).unidadCompra(unidad).precioUnitario(42.0).factorConversion(1.0)
                .compra(CompraModel.builder().fechaCompra(LocalDate.of(2026, 11, 8)).build()).build();
        when(detalleCompraRepository.findPrecioAnteriorPorInsumo(8L, PageRequest.of(0, 1))).thenReturn(List.of(reciente));

        var precios = service.obtenerPreciosAnteriores(List.of(8L));

        assertEquals(1, precios.size());
        assertEquals(42.0, precios.get(8L).precioUnitario());
        assertEquals("m", precios.get(8L).unidadCompraSimbolo());
    }
}
