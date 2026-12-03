package com.mobilesco.mobilesco_back.modules.salidainsumo.application.usecases;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.nullable;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.mobilesco.mobilesco_back.modules.auth.infrastructure.out.persistence.repositories.UsuarioRepository;
import com.mobilesco.mobilesco_back.modules.insumo.application.usecases.StockMinimoNotificacionService;
import com.mobilesco.mobilesco_back.modules.insumo.domain.models.InsumoModel;
import com.mobilesco.mobilesco_back.modules.insumo.infrastructure.out.persistence.repositories.InsumoRepository;
import com.mobilesco.mobilesco_back.modules.kardex.application.usecases.KardexService;
import com.mobilesco.mobilesco_back.modules.salidainsumo.domain.models.SalidaInsumoModel;
import com.mobilesco.mobilesco_back.modules.salidainsumo.domain.models.DetalleSalidaInsumoModel;
import com.mobilesco.mobilesco_back.modules.salidainsumo.infrastructure.in.api.dtos.DetalleSalidaInsumoCreateDTO;
import com.mobilesco.mobilesco_back.modules.salidainsumo.infrastructure.in.api.dtos.SalidaInsumoCreateDTO;
import com.mobilesco.mobilesco_back.modules.salidainsumo.infrastructure.out.persistence.repositories.DetalleSalidaInsumoRepository;
import com.mobilesco.mobilesco_back.modules.salidainsumo.infrastructure.out.persistence.repositories.SalidaInsumoRepository;
import com.mobilesco.mobilesco_back.modules.shared.application.exceptions.ValidationException;
import com.mobilesco.mobilesco_back.modules.unidadmedida.domain.models.UnidadMedidaModel;

class SalidaInsumoServiceValidacionTest {
    @Test
    void eliminarSalidaSoloRevierteStockUnaVez() {
        SalidaInsumoRepository salidas = mock(SalidaInsumoRepository.class);
        DetalleSalidaInsumoRepository detalles = mock(DetalleSalidaInsumoRepository.class);
        InsumoRepository insumos = mock(InsumoRepository.class);
        KardexService kardex = mock(KardexService.class);
        SalidaInsumoService service = new SalidaInsumoService(salidas, detalles, insumos, kardex,
                mock(UsuarioRepository.class), mock(StockMinimoNotificacionService.class));

        SalidaInsumoModel salida = new SalidaInsumoModel();
        salida.setId(7L);
        salida.setActivo(true);
        InsumoModel insumo = new InsumoModel();
        insumo.setId(5L);
        insumo.setStockActual(10.0);
        DetalleSalidaInsumoModel detalle = new DetalleSalidaInsumoModel();
        detalle.setInsumo(insumo);
        detalle.setCantidad(2.0);
        detalle.setCostoUnitario(3.0);
        when(salidas.findByIdForUpdate(7L)).thenReturn(Optional.of(salida));
        when(detalles.findBySalidaInsumoIdOrderByIdAsc(7L)).thenReturn(List.of(detalle));
        when(insumos.findByIdForUpdate(5L)).thenReturn(Optional.of(insumo));

        service.eliminar(7L);
        assertThrows(ValidationException.class, () -> service.eliminar(7L));

        assertEquals(12.0, insumo.getStockActual());
        verify(salidas, times(2)).findByIdForUpdate(7L);
        verify(insumos, times(1)).save(insumo);
        verify(kardex, times(1)).registrarReversaSalida(any(), any(), any(), any(), any(), any(), any(), any());
    }

    @Test
    void cantidadesInvalidasNoCreanSalidaNiAlteranStock() {
        SalidaInsumoRepository salidas = mock(SalidaInsumoRepository.class);
        InsumoRepository insumos = mock(InsumoRepository.class);
        SalidaInsumoService service = new SalidaInsumoService(salidas,
                mock(DetalleSalidaInsumoRepository.class), insumos, mock(KardexService.class),
                mock(UsuarioRepository.class), mock(StockMinimoNotificacionService.class));

        for (double cantidad : new double[] {-1.0, 0.0, Double.NaN, Double.POSITIVE_INFINITY}) {
            DetalleSalidaInsumoCreateDTO detalle = new DetalleSalidaInsumoCreateDTO();
            detalle.setInsumoId(5L);
            detalle.setCantidad(cantidad);
            SalidaInsumoCreateDTO solicitud = new SalidaInsumoCreateDTO();
            solicitud.setTipoSalida("INDIRECTA");
            solicitud.setResponsable("Almacén");
            solicitud.setDetalles(List.of(detalle));

            assertThrows(ValidationException.class, () -> service.crear(solicitud));
        }

        verify(salidas, never()).save(any(SalidaInsumoModel.class));
        verify(insumos, never()).save(any());
    }

    @Test
    void salidaSinExistenciaRequiereConfirmacionYRegistraSaldoNegativoEnKardex() {
        SalidaInsumoRepository salidas = mock(SalidaInsumoRepository.class);
        DetalleSalidaInsumoRepository detalles = mock(DetalleSalidaInsumoRepository.class);
        InsumoRepository insumos = mock(InsumoRepository.class);
        KardexService kardex = mock(KardexService.class);
        SalidaInsumoService service = new SalidaInsumoService(salidas, detalles, insumos, kardex,
                mock(UsuarioRepository.class), mock(StockMinimoNotificacionService.class));

        InsumoModel insumo = new InsumoModel();
        insumo.setId(5L);
        insumo.setStockActual(0.0);
        insumo.setStockApartado(0.0);
        UnidadMedidaModel unidad = new UnidadMedidaModel();
        unidad.setSimbolo("pza");
        insumo.setUnidadMedida(unidad);
        when(insumos.findByIdForUpdate(5L)).thenReturn(Optional.of(insumo));
        when(salidas.saveAndFlush(any())).thenAnswer(invocation -> {
            SalidaInsumoModel salida = invocation.getArgument(0);
            salida.setId(7L);
            return salida;
        });
        when(salidas.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(detalles.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(detalles.findBySalidaInsumoIdOrderByIdAsc(7L)).thenAnswer(invocation -> List.of());
        when(kardex.calcularCostoPromedio(5L)).thenReturn(0.0);

        DetalleSalidaInsumoCreateDTO detalle = new DetalleSalidaInsumoCreateDTO();
        detalle.setInsumoId(5L);
        detalle.setCantidad(3.0);
        SalidaInsumoCreateDTO solicitud = new SalidaInsumoCreateDTO();
        solicitud.setSolicitudId(UUID.randomUUID().toString());
        solicitud.setTipoSalida("INDIRECTA");
        solicitud.setResponsable("Almacén");
        solicitud.setDetalles(List.of(detalle));

        assertThrows(ValidationException.class, () -> service.crear(solicitud));
        assertEquals(0.0, insumo.getStockActual());
        verify(insumos, never()).save(any());

        solicitud.setPermitirSaldoNegativo(true);
        var respuesta = service.crear(solicitud);
        assertEquals(-3.0, insumo.getStockActual());
        assertEquals(true, respuesta.getPermitirSaldoNegativo());
        verify(kardex).registrarSalidaAlmacen(eq(5L), eq(3.0), eq(0.0), eq(7L),
                nullable(String.class), eq(0.0), eq(-3.0));
    }
}
