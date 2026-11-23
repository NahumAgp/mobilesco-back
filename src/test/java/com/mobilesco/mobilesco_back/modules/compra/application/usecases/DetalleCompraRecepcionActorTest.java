package com.mobilesco.mobilesco_back.modules.compra.application.usecases;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.mobilesco.mobilesco_back.modules.compra.domain.models.CompraModel;
import com.mobilesco.mobilesco_back.modules.compra.domain.models.DetalleCompraModel;
import com.mobilesco.mobilesco_back.modules.compra.infrastructure.out.persistence.repositories.CompraRepository;
import com.mobilesco.mobilesco_back.modules.compra.infrastructure.out.persistence.repositories.DetalleCompraRepository;
import com.mobilesco.mobilesco_back.modules.insumo.domain.models.InsumoModel;
import com.mobilesco.mobilesco_back.modules.insumo.infrastructure.out.persistence.repositories.InsumoRepository;
import com.mobilesco.mobilesco_back.modules.kardex.application.usecases.KardexService;
import com.mobilesco.mobilesco_back.modules.kardex.domain.models.MovimientoInsumoModel;
import com.mobilesco.mobilesco_back.modules.unidadmedida.domain.models.UnidadMedidaModel;
import com.mobilesco.mobilesco_back.modules.unidadmedida.infrastructure.out.persistence.repositories.UnidadMedidaRepository;
import com.mobilesco.mobilesco_back.modules.shared.application.exceptions.ValidationException;

class DetalleCompraRecepcionActorTest {

    @Test
    void recepcionesParcialesConservanReceptorYVisitaDeCadaMovimiento() {
        DetalleCompraRepository detalles = mock(DetalleCompraRepository.class);
        CompraRepository compras = mock(CompraRepository.class);
        InsumoRepository insumos = mock(InsumoRepository.class);
        KardexService kardex = mock(KardexService.class);
        DetalleCompraService service = new DetalleCompraService(
                detalles, compras, insumos, mock(UnidadMedidaRepository.class), kardex);

        UnidadMedidaModel unidad = new UnidadMedidaModel();
        unidad.setId(1L);
        unidad.setNombre("Pieza");
        unidad.setSimbolo("pz");
        InsumoModel insumo = InsumoModel.builder()
                .id(5L).nombre("Tela").unidadMedida(unidad).stockActual(0.0).build();
        CompraModel compra = CompraModel.builder().id(7L).folio("COMP-7").estado("PENDIENTE").build();
        DetalleCompraModel detalle = DetalleCompraModel.builder()
                .id(11L).compra(compra).insumo(insumo).unidadCompra(unidad)
                .cantidad(3.0).cantidadRecibida(0.0).factorConversion(1.0)
                .precioUnitario(5.0).build();
        when(detalles.findCompraIdByDetalleId(11L)).thenReturn(Optional.of(7L));
        when(compras.findByIdForUpdate(7L)).thenReturn(Optional.of(compra));
        when(detalles.findById(11L)).thenReturn(Optional.of(detalle));
        when(insumos.findByIdForUpdate(5L)).thenReturn(Optional.of(insumo));
        when(detalles.findByCompraId(7L)).thenReturn(List.of(detalle));
        when(detalles.save(detalle)).thenReturn(detalle);

        String primeraVisita = UUID.randomUUID().toString();
        String segundaVisita = UUID.randomUUID().toString();
        service.recibirParcial(11L, 1.0, "Mensajero A", null, "Almacenista A", primeraVisita);
        service.recibirParcial(11L, 1.0, "Mensajero B", null, "Almacenista B", segundaVisita);

        verify(kardex).registrarEntradaCompra(eq(5L), eq(1.0), eq(5.0), eq("COMP-7"), eq(7L),
                any(), eq(0.0), eq(1.0), eq("Mensajero A"), eq("Almacenista A"), eq(primeraVisita));
        verify(kardex).registrarEntradaCompra(eq(5L), eq(1.0), eq(5.0), eq("COMP-7"), eq(7L),
                any(), eq(1.0), eq(2.0), eq("Mensajero B"), eq("Almacenista B"), eq(segundaVisita));
        assertEquals(2.0, detalle.getCantidadRecibida());
        assertEquals("RECIBIDA_PARCIAL", compra.getEstado());

        when(kardex.buscarEntradaCompraPorRecepcion(7L, 5L, primeraVisita))
                .thenReturn(Optional.of(MovimientoInsumoModel.builder().cantidad(1.0).build()));
        service.recibirParcial(11L, 1.0, "Mensajero A", null, "Almacenista A", primeraVisita);
        assertEquals(2.0, detalle.getCantidadRecibida());
        assertEquals(2.0, insumo.getStockActual());
        assertThrows(ValidationException.class,
                () -> service.recibirParcial(11L, 0.5, "Mensajero A", null, "Almacenista A", primeraVisita));

        service.recibirParcial(11L, 1.0, "Mensajero C", null, "Almacenista C", UUID.randomUUID().toString());
        assertEquals(3.0, detalle.getCantidadRecibida());
        assertEquals(3.0, insumo.getStockActual());
        assertEquals("RECIBIDA", compra.getEstado());
        assertThrows(ValidationException.class,
                () -> service.recibirParcial(11L, 1.0, "Mensajero C", null));
        verify(kardex, org.mockito.Mockito.times(3)).registrarEntradaCompra(
                eq(5L), eq(1.0), eq(5.0), eq("COMP-7"), eq(7L), any(), any(), any(), any(), any(), any());
    }
}
