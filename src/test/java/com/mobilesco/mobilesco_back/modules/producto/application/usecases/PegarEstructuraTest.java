package com.mobilesco.mobilesco_back.modules.producto.application.usecases;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.mobilesco.mobilesco_back.modules.insumo.domain.models.InsumoModel;
import com.mobilesco.mobilesco_back.modules.insumo.infrastructure.out.persistence.repositories.InsumoRepository;
import com.mobilesco.mobilesco_back.modules.operacion.domain.models.OperacionModel;
import com.mobilesco.mobilesco_back.modules.operacion.infrastructure.out.persistence.repositories.OperacionRepository;
import com.mobilesco.mobilesco_back.modules.producto.domain.models.ProductoInsumoModel;
import com.mobilesco.mobilesco_back.modules.producto.domain.models.ProductoModel;
import com.mobilesco.mobilesco_back.modules.producto.domain.models.ProductoOperacionModel;
import com.mobilesco.mobilesco_back.modules.producto.infrastructure.in.api.dtos.PegarInsumosDTO;
import com.mobilesco.mobilesco_back.modules.producto.infrastructure.in.api.dtos.PegarOperacionesDTO;
import com.mobilesco.mobilesco_back.modules.producto.infrastructure.in.api.dtos.ProductoInsumoCreateDTO;
import com.mobilesco.mobilesco_back.modules.producto.infrastructure.in.api.dtos.ProductoOperacionCreateDTO;
import com.mobilesco.mobilesco_back.modules.producto.infrastructure.out.persistence.repositories.ProductoInsumoRepository;
import com.mobilesco.mobilesco_back.modules.producto.infrastructure.out.persistence.repositories.ProductoOperacionRepository;
import com.mobilesco.mobilesco_back.modules.producto.infrastructure.out.persistence.repositories.ProductoRepository;
import com.mobilesco.mobilesco_back.modules.shared.application.exceptions.ValidationException;

@ExtendWith(MockitoExtension.class)
class PegarEstructuraTest {
    @Mock ProductoInsumoRepository productoInsumoRepository;
    @Mock ProductoOperacionRepository productoOperacionRepository;
    @Mock ProductoRepository productoRepository;
    @Mock InsumoRepository insumoRepository;
    @Mock OperacionRepository operacionRepository;
    ProductoInsumoService insumoService;
    ProductoOperacionService operacionService;

    ProductoModel mesa;
    InsumoModel tubo;
    InsumoModel cubierta;
    InsumoModel tornillo;

    @BeforeEach
    void setUp() {
        insumoService = new ProductoInsumoService(productoInsumoRepository, productoRepository, insumoRepository);
        operacionService = new ProductoOperacionService(productoOperacionRepository, productoRepository, operacionRepository);
        mesa = ProductoModel.builder().id(7L).sku("MESA-01").build();
        tubo = InsumoModel.builder().id(30L).nombre("Tubo").build();
        cubierta = InsumoModel.builder().id(31L).nombre("Cubierta").build();
        tornillo = InsumoModel.builder().id(32L).nombre("Tornillo").build();
    }

    private ProductoInsumoCreateDTO insumo(Long insumoId, double cantidad, double desperdicio) {
        ProductoInsumoCreateDTO dto = new ProductoInsumoCreateDTO();
        dto.setInsumoId(insumoId);
        dto.setCantidad(cantidad);
        dto.setDesperdicioPorcentaje(desperdicio);
        return dto;
    }

    @Test
    @SuppressWarnings("unchecked")
    void pegaInsumosEnProductoSinModeloActualizandoYAgregando() {
        ProductoInsumoModel tuboMesa = ProductoInsumoModel.builder().producto(mesa).insumo(tubo).cantidad(1.0).build();
        ProductoInsumoModel cubiertaMesa = ProductoInsumoModel.builder().producto(mesa).insumo(cubierta).cantidad(1.0).build();
        when(productoRepository.findById(7L)).thenReturn(Optional.of(mesa));
        when(productoInsumoRepository.findByProductoId(7L)).thenReturn(List.of(tuboMesa, cubiertaMesa));
        when(insumoRepository.findById(32L)).thenReturn(Optional.of(tornillo));

        var respuesta = insumoService.pegarInsumos(7L, PegarInsumosDTO.builder()
                .insumos(List.of(insumo(30L, 2.5, 5.0), insumo(32L, 8.0, 0.0)))
                .build());

        assertEquals(2.5, tuboMesa.getCantidad());
        assertEquals(5.0, tuboMesa.getDesperdicioPorcentaje());
        assertEquals(1, respuesta.getRenglonesActualizados());
        assertEquals(1, respuesta.getRenglonesAgregados());
        assertEquals(0, respuesta.getRenglonesQuitados());
        verify(productoInsumoRepository, never()).deleteAll(anyList());
        ArgumentCaptor<List<ProductoInsumoModel>> guardados = ArgumentCaptor.forClass(List.class);
        verify(productoInsumoRepository).saveAll(guardados.capture());
        assertEquals(2, guardados.getValue().size());
        assertEquals(tornillo, guardados.getValue().get(1).getInsumo());
        assertEquals(mesa, guardados.getValue().get(1).getProducto());
    }

    @Test
    void reemplazarQuitaLosInsumosQueNoVienenEnLoCopiado() {
        ProductoInsumoModel tuboMesa = ProductoInsumoModel.builder().producto(mesa).insumo(tubo).cantidad(1.0).build();
        ProductoInsumoModel cubiertaMesa = ProductoInsumoModel.builder().producto(mesa).insumo(cubierta).cantidad(1.0).build();
        when(productoRepository.findById(7L)).thenReturn(Optional.of(mesa));
        when(productoInsumoRepository.findByProductoId(7L)).thenReturn(List.of(tuboMesa, cubiertaMesa));

        var respuesta = insumoService.pegarInsumos(7L, PegarInsumosDTO.builder()
                .insumos(List.of(insumo(30L, 3.0, 0.0)))
                .reemplazar(true)
                .build());

        assertEquals(1, respuesta.getRenglonesQuitados());
        verify(productoInsumoRepository).deleteAll(List.of(cubiertaMesa));
    }

    @Test
    void rechazaInsumosRepetidos() {
        when(productoRepository.findById(7L)).thenReturn(Optional.of(mesa));
        assertThrows(ValidationException.class, () -> insumoService.pegarInsumos(7L, PegarInsumosDTO.builder()
                .insumos(List.of(insumo(30L, 1.0, 0.0), insumo(30L, 2.0, 0.0)))
                .build()));
        verify(productoInsumoRepository, never()).saveAll(anyList());
    }

    @Test
    @SuppressWarnings("unchecked")
    void pegaOperacionesPrimeroEnElOrdenCopiadoYConservaLasDemas() {
        OperacionModel corte = OperacionModel.builder().id(50L).tiempoOperacion(0.5).costoMinuto(2.0).activo(true).build();
        OperacionModel pintura = OperacionModel.builder().id(51L).tiempoOperacion(1.0).costoMinuto(1.0).activo(true).build();
        OperacionModel empaque = OperacionModel.builder().id(52L).tiempoOperacion(2.0).costoMinuto(1.0).activo(true).build();
        ProductoOperacionModel empaqueMesa = ProductoOperacionModel.builder().producto(mesa).operacion(empaque)
                .cantidad(1).orden(1).activo(true).build();
        ProductoOperacionModel corteMesa = ProductoOperacionModel.builder().producto(mesa).operacion(corte)
                .cantidad(4).orden(2).activo(true).build();
        when(productoRepository.findById(7L)).thenReturn(Optional.of(mesa));
        when(productoOperacionRepository.findByProductoIdOrderByOrdenAsc(7L))
                .thenReturn(new ArrayList<>(List.of(empaqueMesa, corteMesa)));
        when(operacionRepository.findById(51L)).thenReturn(Optional.of(pintura));

        var respuesta = operacionService.pegarOperaciones(7L, PegarOperacionesDTO.builder()
                .operaciones(List.of(
                        ProductoOperacionCreateDTO.builder().operacionId(50L).cantidad(12).build(),
                        ProductoOperacionCreateDTO.builder().operacionId(51L).cantidad(1).build()))
                .build());

        assertEquals(12, corteMesa.getCantidad());
        assertEquals(1, corteMesa.getOrden());
        assertEquals(6.0, corteMesa.getTiempoTotal());
        assertEquals(3, empaqueMesa.getOrden());
        assertEquals(1, respuesta.getRenglonesActualizados());
        assertEquals(1, respuesta.getRenglonesAgregados());
        assertEquals(0, respuesta.getRenglonesQuitados());
        ArgumentCaptor<List<ProductoOperacionModel>> guardadas = ArgumentCaptor.forClass(List.class);
        verify(productoOperacionRepository).saveAll(guardadas.capture());
        ProductoOperacionModel nueva = guardadas.getValue().get(1);
        assertEquals(pintura, nueva.getOperacion());
        assertEquals(2, nueva.getOrden());
    }

    @Test
    void reemplazarQuitaLasOperacionesQueNoVienen() {
        OperacionModel corte = OperacionModel.builder().id(50L).tiempoOperacion(0.5).costoMinuto(2.0).activo(true).build();
        OperacionModel empaque = OperacionModel.builder().id(52L).tiempoOperacion(2.0).costoMinuto(1.0).activo(true).build();
        ProductoOperacionModel empaqueMesa = ProductoOperacionModel.builder().producto(mesa).operacion(empaque)
                .cantidad(1).orden(1).activo(true).build();
        ProductoOperacionModel corteMesa = ProductoOperacionModel.builder().producto(mesa).operacion(corte)
                .cantidad(4).orden(2).activo(true).build();
        when(productoRepository.findById(7L)).thenReturn(Optional.of(mesa));
        when(productoOperacionRepository.findByProductoIdOrderByOrdenAsc(7L)).thenReturn(List.of(empaqueMesa, corteMesa));

        var respuesta = operacionService.pegarOperaciones(7L, PegarOperacionesDTO.builder()
                .operaciones(List.of(ProductoOperacionCreateDTO.builder().operacionId(50L).cantidad(2).build()))
                .reemplazar(true)
                .build());

        assertEquals(1, respuesta.getRenglonesQuitados());
        assertEquals(1, corteMesa.getOrden());
        verify(productoOperacionRepository).deleteAll(List.of(empaqueMesa));
    }
}
