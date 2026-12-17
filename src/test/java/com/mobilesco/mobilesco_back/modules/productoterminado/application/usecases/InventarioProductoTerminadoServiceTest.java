package com.mobilesco.mobilesco_back.modules.productoterminado.application.usecases;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.*;
import org.mockito.junit.jupiter.MockitoExtension;
import com.mobilesco.mobilesco_back.modules.pedidoventa.domain.models.*;
import com.mobilesco.mobilesco_back.modules.pedidoventa.infrastructure.out.persistence.repositories.PedidoVentaDetalleRepository;
import com.mobilesco.mobilesco_back.modules.producto.domain.models.ProductoModel;
import com.mobilesco.mobilesco_back.modules.producto.infrastructure.out.persistence.repositories.ProductoRepository;
import com.mobilesco.mobilesco_back.modules.productoterminado.domain.models.*;
import com.mobilesco.mobilesco_back.modules.productoterminado.infrastructure.in.api.dtos.InventarioProductoTerminadoResponseDTO;
import com.mobilesco.mobilesco_back.modules.productoterminado.infrastructure.in.api.dtos.ProductoTerminadoDTO;
import com.mobilesco.mobilesco_back.modules.productoterminado.infrastructure.out.persistence.repositories.*;
import com.mobilesco.mobilesco_back.modules.shared.application.exceptions.ValidationException;

@ExtendWith(MockitoExtension.class)
class InventarioProductoTerminadoServiceTest {
    @Mock InventarioProductoTerminadoRepository inventarioRepository;
    @Mock MovimientoProductoTerminadoRepository movimientoRepository;
    @Mock PedidoVentaDetalleRepository pedidoDetalleRepository;
    @Mock ProductoRepository productoRepository;
    @InjectMocks InventarioProductoTerminadoService service;

    private final ProductoModel silla = ProductoModel.builder().id(7L).sku("SILLA-01").nombre("Silla apilable").build();

    private InventarioProductoTerminadoModel inventario(String color, String existencia, String reservado) {
        return InventarioProductoTerminadoModel.builder().id(1L).producto(silla).color(color)
                .existencia(new BigDecimal(existencia)).reservado(new BigDecimal(reservado)).build();
    }

    private PedidoVentaDetalleModel partida(String color, String solicitada) {
        return PedidoVentaDetalleModel.builder().id(11L).producto(silla).skuSnapshot("SILLA-01").nombreSnapshot("Silla apilable")
                .colorEstructura(color).cantidadSolicitada(new BigDecimal(solicitada)).cantidadProducida(BigDecimal.ZERO)
                .cantidadReservada(BigDecimal.ZERO).cantidadEntregada(BigDecimal.ZERO).build();
    }

    @Test
    void alConfirmarSoloApartaPiezasLibresDelMismoColor() {
        var gris = inventario("GRIS", "10", "4");
        when(inventarioRepository.findForUpdate(7L, "GRIS")).thenReturn(Optional.of(gris));
        var detalle = partida("gris ", "8");
        var pedido = PedidoVentaModel.builder().detalles(new ArrayList<>(List.of(detalle))).build();

        service.reservarDisponibles(pedido);

        assertThat(detalle.getCantidadReservada()).isEqualByComparingTo("6");
        assertThat(gris.getReservado()).isEqualByComparingTo("10");
        verify(inventarioRepository, never()).findForUpdate(7L, "NEGRO");
    }

    @Test
    void laSalidaPorAjusteNoTocaLoApartadoParaUnaVenta() {
        when(productoRepository.findById(7L)).thenReturn(Optional.of(silla));
        when(inventarioRepository.findForUpdate(7L, "NEGRO")).thenReturn(Optional.of(inventario("NEGRO", "5", "3")));
        var ajuste = new ProductoTerminadoDTO.Ajuste(7L, "negro", ProductoTerminadoDTO.TipoAjuste.SALIDA, new BigDecimal("3"), "Conteo");

        assertThatThrownBy(() -> service.ajustar(ajuste, "almacen")).isInstanceOf(ValidationException.class)
                .hasMessageContaining("Sólo hay 2 piezas libres");
        verify(movimientoRepository, never()).save(any());
    }

    @Test
    void laEntradaPorAjusteRegistraElMotivo() {
        var negro = inventario("NEGRO", "0", "0");
        when(productoRepository.findById(7L)).thenReturn(Optional.of(silla));
        when(inventarioRepository.findForUpdate(7L, "NEGRO")).thenReturn(Optional.of(negro));

        service.ajustar(new ProductoTerminadoDTO.Ajuste(7L, "Negro", ProductoTerminadoDTO.TipoAjuste.ENTRADA,
                new BigDecimal("12"), "Conteo inicial"), "almacen");

        assertThat(negro.getExistencia()).isEqualByComparingTo("12");
        ArgumentCaptor<MovimientoProductoTerminadoModel> movimiento = ArgumentCaptor.forClass(MovimientoProductoTerminadoModel.class);
        verify(movimientoRepository).save(movimiento.capture());
        assertThat(movimiento.getValue().getTipo()).isEqualTo(TipoMovimientoProductoTerminado.AJUSTE_ENTRADA);
        assertThat(movimiento.getValue().getObservaciones()).isEqualTo("Conteo inicial");
    }

    @Test
    void noEntraProductoSinColor() {
        when(productoRepository.findById(7L)).thenReturn(Optional.of(silla));
        when(inventarioRepository.findForUpdate(7L, "SIN COLOR")).thenReturn(Optional.of(inventario("SIN COLOR", "4", "0")));

        assertThatThrownBy(() -> service.ajustar(new ProductoTerminadoDTO.Ajuste(7L, "sin color",
                ProductoTerminadoDTO.TipoAjuste.ENTRADA, BigDecimal.ONE, "Conteo"), "almacen"))
                .hasMessageContaining("Indica el color");
    }

    @Test
    void listaLoApartadoConSuDuenoYLoLibreAparte() {
        var cliente = com.mobilesco.mobilesco_back.modules.cliente.domain.models.ClienteModel.builder().id(3L).nombre("Colegio A").build();
        var pedido = PedidoVentaModel.builder().id(20L).folio("PV-2026-00012").cliente(cliente).build();
        var detalle = partida("NEGRO", "40");
        detalle.setPedido(pedido);
        detalle.setCantidadReservada(new BigDecimal("40"));
        when(inventarioRepository.partidasConDueno()).thenReturn(List.of(detalle));
        when(inventarioRepository.conLibres()).thenReturn(List.of(inventario("GRIS", "6", "0")));

        var pagina = service.listar(null, false, 0, 20);
        assertThat(pagina.getContent()).extracting(InventarioProductoTerminadoResponseDTO::getEstado,
                InventarioProductoTerminadoResponseDTO::getColor, InventarioProductoTerminadoResponseDTO::getClienteNombre)
                .containsExactly(tuple("LIBRE", "GRIS", null), tuple("POR_ENTREGAR", "NEGRO", "Colegio A"));

        assertThat(service.listar("colegio", false, 0, 20).getContent()).singleElement()
                .satisfies(f -> assertThat(f.getPedidoFolio()).isEqualTo("PV-2026-00012"));
        assertThat(service.listar(null, true, 0, 20).getContent()).singleElement()
                .satisfies(f -> assertThat(f.getEstado()).isEqualTo("LIBRE"));
    }
}
