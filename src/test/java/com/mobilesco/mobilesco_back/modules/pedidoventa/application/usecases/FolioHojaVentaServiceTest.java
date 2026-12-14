package com.mobilesco.mobilesco_back.modules.pedidoventa.application.usecases;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.mobilesco.mobilesco_back.modules.pedidoventa.domain.models.FolioHojaVentaModel;
import com.mobilesco.mobilesco_back.modules.pedidoventa.domain.models.PedidoVentaModel;
import com.mobilesco.mobilesco_back.modules.pedidoventa.domain.models.TipoHojaVenta;
import com.mobilesco.mobilesco_back.modules.pedidoventa.infrastructure.in.api.dtos.VentaDTO.NuevoFolioHoja;
import com.mobilesco.mobilesco_back.modules.pedidoventa.infrastructure.out.persistence.repositories.FolioHojaVentaRepository;
import com.mobilesco.mobilesco_back.modules.pedidoventa.infrastructure.out.persistence.repositories.PedidoVentaRepository;
import com.mobilesco.mobilesco_back.modules.shared.application.exceptions.ValidationException;

@ExtendWith(MockitoExtension.class)
class FolioHojaVentaServiceTest {
    @Mock PedidoVentaRepository pedidoRepository;
    @Mock FolioHojaVentaRepository folioRepository;
    @InjectMocks FolioHojaVentaService service;

    @Test
    void siguienteEsElMayorNumericoMasUnoConservandoCeros() {
        assertThat(FolioHojaVentaService.siguiente(List.of("807", "808", "A-900", "99"))).isEqualTo("809");
        assertThat(FolioHojaVentaService.siguiente(List.of("0099"))).isEqualTo("0100");
        assertThat(FolioHojaVentaService.siguiente(List.of("999"))).isEqualTo("1000");
        assertThat(FolioHojaVentaService.siguiente(List.of("SIN-NUMERO"))).isNull();
    }

    @Test
    void registraLaHojaConFolioNormalizado() {
        var pedido = PedidoVentaModel.builder().id(5L).folio("PV-2026-00005").build();
        when(pedidoRepository.findById(5L)).thenReturn(Optional.of(pedido));
        when(folioRepository.findByTipoAndFolio(TipoHojaVenta.PEDIDO, "808")).thenReturn(Optional.empty());
        when(folioRepository.save(any())).thenAnswer(i -> i.getArgument(0));

        var registro = service.registrar(5L, new NuevoFolioHoja(TipoHojaVenta.PEDIDO, " 808 "), "ventas@mobilesco");

        assertThat(registro.folio()).isEqualTo("808");
        assertThat(registro.tipo()).isEqualTo(TipoHojaVenta.PEDIDO);
        assertThat(registro.registradoPor()).isEqualTo("ventas@mobilesco");
    }

    @Test
    void reimprimirEnLaMismaHojaNoDuplica() {
        var pedido = PedidoVentaModel.builder().id(5L).folio("PV-2026-00005").build();
        var existente = FolioHojaVentaModel.builder().id(1L).pedido(pedido).tipo(TipoHojaVenta.PEDIDO).folio("808").registradoPor("x").build();
        when(pedidoRepository.findById(5L)).thenReturn(Optional.of(pedido));
        when(folioRepository.findByTipoAndFolio(TipoHojaVenta.PEDIDO, "808")).thenReturn(Optional.of(existente));

        assertThat(service.registrar(5L, new NuevoFolioHoja(TipoHojaVenta.PEDIDO, "808"), "y").id()).isEqualTo(1L);
        verify(folioRepository, never()).save(any());
    }

    @Test
    void rechazaHojaUsadaPorOtraVenta() {
        var pedido = PedidoVentaModel.builder().id(5L).folio("PV-2026-00005").build();
        var otra = PedidoVentaModel.builder().id(9L).folio("PV-2026-00009").build();
        when(pedidoRepository.findById(5L)).thenReturn(Optional.of(pedido));
        when(folioRepository.findByTipoAndFolio(TipoHojaVenta.RECIBO_ENTREGA, "120")).thenReturn(Optional.of(
                FolioHojaVentaModel.builder().pedido(otra).tipo(TipoHojaVenta.RECIBO_ENTREGA).folio("120").build()));

        assertThatThrownBy(() -> service.registrar(5L, new NuevoFolioHoja(TipoHojaVenta.RECIBO_ENTREGA, "120"), "y"))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("recibo de entrega Nº 120").hasMessageContaining("PV-2026-00009");
    }
}
