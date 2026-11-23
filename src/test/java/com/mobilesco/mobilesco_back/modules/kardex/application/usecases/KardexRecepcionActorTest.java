package com.mobilesco.mobilesco_back.modules.kardex.application.usecases;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.Optional;

import org.junit.jupiter.api.Test;

import com.mobilesco.mobilesco_back.modules.compra.infrastructure.out.persistence.repositories.CompraRepository;
import com.mobilesco.mobilesco_back.modules.compra.infrastructure.out.persistence.repositories.DetalleCompraRepository;
import com.mobilesco.mobilesco_back.modules.insumo.domain.models.InsumoModel;
import com.mobilesco.mobilesco_back.modules.insumo.infrastructure.out.persistence.repositories.InsumoRepository;
import com.mobilesco.mobilesco_back.modules.kardex.domain.models.MovimientoInsumoModel;
import com.mobilesco.mobilesco_back.modules.kardex.infrastructure.out.persistence.repositories.KardexRepository;
import com.mobilesco.mobilesco_back.modules.unidadmedida.domain.models.UnidadMedidaModel;

class KardexRecepcionActorTest {

    @Test
    void persisteYExponeLasIdentidadesDeLaRecepcion() {
        KardexRepository movimientos = mock(KardexRepository.class);
        InsumoRepository insumos = mock(InsumoRepository.class);
        KardexService service = new KardexService(movimientos, insumos,
                mock(CompraRepository.class), mock(DetalleCompraRepository.class));
        UnidadMedidaModel unidad = new UnidadMedidaModel();
        unidad.setSimbolo("pz");
        InsumoModel insumo = InsumoModel.builder()
                .id(3L).nombre("Tela").unidadMedida(unidad).build();
        when(insumos.findById(3L)).thenReturn(Optional.of(insumo));
        when(movimientos.save(any(MovimientoInsumoModel.class))).thenAnswer(invocation -> {
            MovimientoInsumoModel movimiento = invocation.getArgument(0);
            movimiento.setId(9L);
            return movimiento;
        });

        var respuesta = service.registrarEntradaCompra(3L, 2.0, 5.0, "COMP-7", 7L,
                "Entrada por compra", 0.0, 2.0, "Mensajero", "Almacenista", "visita-1");

        assertEquals("Mensajero", respuesta.getEntregadoPor());
        assertEquals("Almacenista", respuesta.getRecibidoPor());
        assertEquals("visita-1", respuesta.getRecepcionId());
    }

    @Test
    void distingueSalidaDeAlmacenYReversaDeUnaOrdenDeProduccion() {
        KardexRepository movimientos = mock(KardexRepository.class);
        InsumoRepository insumos = mock(InsumoRepository.class);
        KardexService service = new KardexService(movimientos, insumos,
                mock(CompraRepository.class), mock(DetalleCompraRepository.class));
        UnidadMedidaModel unidad = new UnidadMedidaModel();
        unidad.setSimbolo("pz");
        InsumoModel insumo = InsumoModel.builder().id(3L).nombre("Tela").unidadMedida(unidad).build();
        when(insumos.findById(3L)).thenReturn(Optional.of(insumo));
        when(movimientos.save(any(MovimientoInsumoModel.class))).thenAnswer(invocation -> {
            MovimientoInsumoModel movimiento = invocation.getArgument(0);
            movimiento.setId(9L);
            return movimiento;
        });

        var salida = service.registrarSalidaAlmacen(3L, 2.0, 5.0, 17L, "Salida manual", 10.0, 8.0);
        var reversa = service.registrarReversaSalida(3L, 2.0, 5.0, 17L, "Error de captura", 8.0, 10.0, "u");
        var produccion = service.registrarSalidaProduccion(3L, 1.0, 5.0, 24L,
                "OP-24", null, 10.0, 9.0, 18L);

        assertEquals("SALIDA_ALMACEN", salida.getConcepto());
        assertEquals(17L, salida.getSalidaInsumoId());
        assertEquals(null, salida.getProduccionId());
        assertEquals("DEVOLUCION", reversa.getConcepto());
        assertEquals(17L, reversa.getSalidaInsumoId());
        assertEquals(null, reversa.getProduccionId());
        assertEquals("PRODUCCION", produccion.getConcepto());
        assertEquals(18L, produccion.getSalidaInsumoId());
        assertEquals(24L, produccion.getProduccionId());
    }
}
