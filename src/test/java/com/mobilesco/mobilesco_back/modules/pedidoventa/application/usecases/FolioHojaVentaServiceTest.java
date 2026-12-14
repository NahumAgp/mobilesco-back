package com.mobilesco.mobilesco_back.modules.pedidoventa.application.usecases;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.mobilesco.mobilesco_back.modules.pedidoventa.domain.models.FolioHojaVentaModel;
import com.mobilesco.mobilesco_back.modules.pedidoventa.domain.models.FormatoMembretadoModel;
import com.mobilesco.mobilesco_back.modules.pedidoventa.domain.models.PedidoVentaModel;
import com.mobilesco.mobilesco_back.modules.pedidoventa.domain.models.TipoHojaVenta;
import com.mobilesco.mobilesco_back.modules.pedidoventa.infrastructure.in.api.dtos.VentaDTO.NuevoFolioHoja;
import com.mobilesco.mobilesco_back.modules.pedidoventa.infrastructure.out.persistence.repositories.FolioHojaVentaRepository;
import com.mobilesco.mobilesco_back.modules.pedidoventa.infrastructure.out.persistence.repositories.FormatoMembretadoRepository;
import com.mobilesco.mobilesco_back.modules.pedidoventa.infrastructure.out.persistence.repositories.PedidoVentaRepository;
import com.mobilesco.mobilesco_back.modules.shared.application.exceptions.ValidationException;

@ExtendWith(MockitoExtension.class)
class FolioHojaVentaServiceTest {
    @Mock PedidoVentaRepository pedidoRepository;
    @Mock FolioHojaVentaRepository folioRepository;
    @Mock FormatoMembretadoRepository formatoRepository;
    @InjectMocks FolioHojaVentaService service;

    private final PedidoVentaModel pedido = PedidoVentaModel.builder().id(5L).folio("PV-2026-00005").build();

    private FormatoMembretadoModel formato(TipoHojaVenta tipo, String siguiente) {
        var formato = FormatoMembretadoModel.builder().tipo(tipo).folioSiguiente(siguiente).build();
        when(formatoRepository.bloquear(tipo)).thenReturn(Optional.of(formato));
        return formato;
    }

    private FolioHojaVentaModel hoja(PedidoVentaModel venta, String folio) {
        return FolioHojaVentaModel.builder().id(1L).pedido(venta).tipo(TipoHojaVenta.PEDIDO).folio(folio).registradoPor("x").build();
    }

    @Test
    void siguienteSumaUnoConservandoSerieYCeros() {
        assertThat(FolioHojaVentaService.siguiente("808")).isEqualTo("809");
        assertThat(FolioHojaVentaService.siguiente("0099")).isEqualTo("0100");
        assertThat(FolioHojaVentaService.siguiente("999")).isEqualTo("1000");
        assertThat(FolioHojaVentaService.siguiente("A-099")).isEqualTo("A-100");
        assertThat(FolioHojaVentaService.siguiente("SIN-NUMERO")).isNull();
    }

    @Test
    void registraLaHojaYAvanzaElFolio() {
        var formato = formato(TipoHojaVenta.PEDIDO, null);
        when(pedidoRepository.findById(5L)).thenReturn(Optional.of(pedido));
        when(folioRepository.save(any())).thenAnswer(i -> i.getArgument(0));

        var registro = service.registrar(5L, new NuevoFolioHoja(TipoHojaVenta.PEDIDO, " 808 ", null), "ventas@mobilesco");

        assertThat(registro).singleElement().satisfies(r -> {
            assertThat(r.folio()).isEqualTo("808");
            assertThat(r.registradoPor()).isEqualTo("ventas@mobilesco");
        });
        assertThat(formato.getFolioSiguiente()).isEqualTo("809");
    }

    @Test
    void unDocumentoDeVariasHojasTomaFoliosSeguidos() {
        var formato = formato(TipoHojaVenta.PEDIDO, "0809");
        when(pedidoRepository.findById(5L)).thenReturn(Optional.of(pedido));
        when(folioRepository.save(any())).thenAnswer(i -> i.getArgument(0));

        var registros = service.registrar(5L, new NuevoFolioHoja(TipoHojaVenta.PEDIDO, "0809", 3), "y");

        assertThat(registros).extracting("folio").containsExactly("0809", "0810", "0811");
        assertThat(formato.getFolioSiguiente()).isEqualTo("0812");
    }

    @Test
    void reimprimirNoDuplicaNiRegresaElFolio() {
        var formato = formato(TipoHojaVenta.PEDIDO, "815");
        when(pedidoRepository.findById(5L)).thenReturn(Optional.of(pedido));
        when(folioRepository.findByTipoAndFolio(TipoHojaVenta.PEDIDO, "808")).thenReturn(Optional.of(hoja(pedido, "808")));

        assertThat(service.registrar(5L, new NuevoFolioHoja(TipoHojaVenta.PEDIDO, "808", 1), "y")).extracting("id").containsExactly(1L);
        verify(folioRepository, never()).save(any());
        assertThat(formato.getFolioSiguiente()).isEqualTo("815");
    }

    @Test
    void rechazaHojaUsadaPorOtraVenta() {
        formato(TipoHojaVenta.PEDIDO, "120");
        var otra = PedidoVentaModel.builder().id(9L).folio("PV-2026-00009").build();
        when(pedidoRepository.findById(5L)).thenReturn(Optional.of(pedido));
        when(folioRepository.findByTipoAndFolio(TipoHojaVenta.PEDIDO, "120")).thenReturn(Optional.of(hoja(otra, "120")));

        assertThatThrownBy(() -> service.registrar(5L, new NuevoFolioHoja(TipoHojaVenta.PEDIDO, "120", 1), "y"))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("pedido Nº 120").hasMessageContaining("PV-2026-00009");
    }

    @Test
    void ajustarCambiaElFolioPeroNoAUnoUsadoNiSinNumero() {
        var formato = formato(TipoHojaVenta.PEDIDO, "815");
        assertThat(service.ajustar(TipoHojaVenta.PEDIDO, " b-001 ", "y")).isEqualTo("B-001");
        assertThat(formato.getFolioSiguiente()).isEqualTo("B-001");

        when(folioRepository.findByTipoAndFolio(TipoHojaVenta.PEDIDO, "808")).thenReturn(Optional.of(hoja(pedido, "808")));
        assertThatThrownBy(() -> service.ajustar(TipoHojaVenta.PEDIDO, "808", "y")).hasMessageContaining("ya se usó");
        assertThatThrownBy(() -> service.ajustar(TipoHojaVenta.PEDIDO, "ABC", "y")).hasMessageContaining("terminar en número");
        assertThat(formato.getFolioSiguiente()).isEqualTo("B-001");
    }

    @Test
    void elSiguienteSaltaLosFoliosYaUsados() {
        when(folioRepository.existsByTipoAndFolio(TipoHojaVenta.PEDIDO, "808")).thenReturn(true);
        when(folioRepository.existsByTipoAndFolio(TipoHojaVenta.PEDIDO, "809")).thenReturn(false);
        assertThat(service.disponible(TipoHojaVenta.PEDIDO, "808")).isEqualTo("809");
        assertThat(service.disponible(TipoHojaVenta.PEDIDO, null)).isNull();
    }
}
