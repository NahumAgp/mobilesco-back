package com.mobilesco.mobilesco_back.modules.producto.application.usecases;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.mobilesco.mobilesco_back.modules.insumo.domain.models.InsumoModel;
import com.mobilesco.mobilesco_back.modules.insumo.infrastructure.out.persistence.repositories.InsumoRepository;
import com.mobilesco.mobilesco_back.modules.modelo.domain.models.ModeloModel;
import com.mobilesco.mobilesco_back.modules.operacion.domain.models.OperacionModel;
import com.mobilesco.mobilesco_back.modules.operacion.infrastructure.out.persistence.repositories.OperacionRepository;
import com.mobilesco.mobilesco_back.modules.producto.domain.models.ProductoInsumoModel;
import com.mobilesco.mobilesco_back.modules.producto.domain.models.ProductoModel;
import com.mobilesco.mobilesco_back.modules.producto.domain.models.ProductoOperacionModel;
import com.mobilesco.mobilesco_back.modules.producto.infrastructure.in.api.dtos.AplicarInsumosVariantesDTO;
import com.mobilesco.mobilesco_back.modules.producto.infrastructure.in.api.dtos.AplicarOperacionesVariantesDTO;
import com.mobilesco.mobilesco_back.modules.producto.infrastructure.in.api.dtos.ProductoInsumoCreateDTO;
import com.mobilesco.mobilesco_back.modules.producto.infrastructure.in.api.dtos.ProductoOperacionCreateDTO;
import com.mobilesco.mobilesco_back.modules.producto.infrastructure.out.persistence.repositories.ProductoInsumoRepository;
import com.mobilesco.mobilesco_back.modules.producto.infrastructure.out.persistence.repositories.ProductoOperacionRepository;
import com.mobilesco.mobilesco_back.modules.producto.infrastructure.out.persistence.repositories.ProductoRepository;
import com.mobilesco.mobilesco_back.modules.shared.application.exceptions.ValidationException;

@ExtendWith(MockitoExtension.class)
class AplicarEstructuraVariantesTest {
    @Mock ProductoInsumoRepository productoInsumoRepository;
    @Mock ProductoOperacionRepository productoOperacionRepository;
    @Mock ProductoRepository productoRepository;
    @Mock InsumoRepository insumoRepository;
    @Mock OperacionRepository operacionRepository;
    ProductoInsumoService insumoService;
    ProductoOperacionService operacionService;

    ModeloModel modelo;
    ProductoModel negro;
    ProductoModel amarillo;
    InsumoModel tubo;
    InsumoModel conchaNegra;

    @BeforeEach
    void setUp() {
        insumoService = new ProductoInsumoService(productoInsumoRepository, productoRepository, insumoRepository);
        operacionService = new ProductoOperacionService(productoOperacionRepository, productoRepository, operacionRepository);
        modelo = new ModeloModel();
        modelo.setId(10L);
        negro = ProductoModel.builder().id(1L).sku("BC-NE").modelo(modelo).build();
        amarillo = ProductoModel.builder().id(2L).sku("BC-AM").modelo(modelo).build();
        tubo = InsumoModel.builder().id(30L).nombre("Tubo").build();
        conchaNegra = InsumoModel.builder().id(31L).nombre("Concha negra").build();
    }

    private ProductoInsumoCreateDTO cantidad(Long insumoId, double valor) {
        ProductoInsumoCreateDTO dto = new ProductoInsumoCreateDTO();
        dto.setInsumoId(insumoId);
        dto.setCantidad(valor);
        dto.setDesperdicioPorcentaje(0.0);
        return dto;
    }

    @Test
    void porDefectoSoloActualizaInsumosQueLaVarianteYaTiene() {
        ProductoInsumoModel tuboNegro = ProductoInsumoModel.builder().producto(negro).insumo(tubo).cantidad(4.0).build();
        ProductoInsumoModel conchaEnNegro = ProductoInsumoModel.builder().producto(negro).insumo(conchaNegra).cantidad(1.0).build();
        ProductoInsumoModel tuboAmarillo = ProductoInsumoModel.builder().producto(amarillo).insumo(tubo).cantidad(4.0).build();
        when(productoRepository.findById(1L)).thenReturn(Optional.of(negro));
        when(productoRepository.findAllById(anyCollection())).thenReturn(List.of(amarillo));
        when(productoInsumoRepository.findByProductoId(1L)).thenReturn(List.of(tuboNegro, conchaEnNegro));
        when(productoInsumoRepository.findByProductoId(2L)).thenReturn(List.of(tuboAmarillo));

        var respuesta = insumoService.aplicarAVariantes(1L, AplicarInsumosVariantesDTO.builder()
                .productosDestinoIds(List.of(2L))
                .insumos(List.of(cantidad(30L, 4.5), cantidad(31L, 1.0)))
                .build());

        assertEquals(4.5, tuboAmarillo.getCantidad());
        assertEquals(1, respuesta.getRenglonesActualizados());
        assertEquals(0, respuesta.getRenglonesAgregados());
        assertEquals(1, respuesta.getRenglonesOmitidos());
        assertEquals(List.of("BC-AM"), respuesta.getProductosSku());
        verify(productoInsumoRepository).saveAll(List.of(tuboAmarillo));
    }

    @Test
    void agregaInsumosFaltantesSoloSiSePide() {
        ProductoInsumoModel conchaEnNegro = ProductoInsumoModel.builder().producto(negro).insumo(conchaNegra)
                .cantidad(1.0).observaciones("Concha").build();
        when(productoRepository.findById(1L)).thenReturn(Optional.of(negro));
        when(productoRepository.findAllById(anyCollection())).thenReturn(List.of(amarillo));
        when(productoInsumoRepository.findByProductoId(1L)).thenReturn(List.of(conchaEnNegro));
        when(productoInsumoRepository.findByProductoId(2L)).thenReturn(List.of());

        var respuesta = insumoService.aplicarAVariantes(1L, AplicarInsumosVariantesDTO.builder()
                .productosDestinoIds(List.of(2L))
                .insumos(List.of(cantidad(31L, 2.0)))
                .agregarFaltantes(true)
                .build());

        assertEquals(1, respuesta.getRenglonesAgregados());
        assertEquals(0, respuesta.getRenglonesOmitidos());
        verify(productoInsumoRepository).saveAll(anyList());
    }

    @Test
    void rechazaVariantesDeOtroModelo() {
        ModeloModel otroModelo = new ModeloModel();
        otroModelo.setId(99L);
        ProductoModel ajeno = ProductoModel.builder().id(3L).sku("OTRO").modelo(otroModelo).build();
        when(productoRepository.findById(1L)).thenReturn(Optional.of(negro));
        when(productoRepository.findAllById(anyCollection())).thenReturn(List.of(ajeno));

        assertThrows(ValidationException.class, () -> insumoService.aplicarAVariantes(1L,
                AplicarInsumosVariantesDTO.builder()
                        .productosDestinoIds(List.of(3L))
                        .insumos(List.of(cantidad(30L, 1.0)))
                        .build()));
        verify(productoInsumoRepository, never()).saveAll(anyList());
    }

    @Test
    void rechazaQueLaVarianteDeOrigenSeaDestino() {
        when(productoRepository.findById(1L)).thenReturn(Optional.of(negro));

        assertThrows(ValidationException.class, () -> insumoService.aplicarAVariantes(1L,
                AplicarInsumosVariantesDTO.builder()
                        .productosDestinoIds(List.of(1L))
                        .insumos(List.of(cantidad(30L, 1.0)))
                        .build()));
    }

    @Test
    void copiaCantidadYOrdenDeOperacionesYRecalculaTotales() {
        OperacionModel corte = OperacionModel.builder().id(50L).tiempoOperacion(0.5).costoMinuto(2.0).activo(true).build();
        OperacionModel pintura = OperacionModel.builder().id(51L).tiempoOperacion(1.0).costoMinuto(1.0).activo(true).build();
        ProductoOperacionModel corteNegro = ProductoOperacionModel.builder().producto(negro).operacion(corte)
                .cantidad(12).orden(1).activo(true).build();
        ProductoOperacionModel pinturaNegro = ProductoOperacionModel.builder().producto(negro).operacion(pintura)
                .cantidad(1).orden(2).activo(true).build();
        ProductoOperacionModel corteAmarillo = ProductoOperacionModel.builder().producto(amarillo).operacion(corte)
                .cantidad(10).orden(3).activo(true).build();
        when(productoRepository.findById(1L)).thenReturn(Optional.of(negro));
        when(productoRepository.findAllById(anyCollection())).thenReturn(List.of(amarillo));
        when(productoOperacionRepository.findByProductoIdOrderByOrdenAsc(1L)).thenReturn(List.of(corteNegro, pinturaNegro));
        when(productoOperacionRepository.findByProductoIdOrderByOrdenAsc(2L)).thenReturn(List.of(corteAmarillo));

        var respuesta = operacionService.aplicarAVariantes(1L, AplicarOperacionesVariantesDTO.builder()
                .productosDestinoIds(List.of(2L))
                .operaciones(List.of(
                        ProductoOperacionCreateDTO.builder().operacionId(50L).cantidad(12).orden(1).build(),
                        ProductoOperacionCreateDTO.builder().operacionId(51L).cantidad(1).orden(2).build()))
                .build());

        assertEquals(12, corteAmarillo.getCantidad());
        assertEquals(1, corteAmarillo.getOrden());
        assertEquals(6.0, corteAmarillo.getTiempoTotal());
        assertEquals(12.0, corteAmarillo.getImporteActividad());
        assertEquals(1, respuesta.getRenglonesActualizados());
        assertEquals(1, respuesta.getRenglonesOmitidos());
        assertEquals(0, respuesta.getRenglonesAgregados());
    }
}
