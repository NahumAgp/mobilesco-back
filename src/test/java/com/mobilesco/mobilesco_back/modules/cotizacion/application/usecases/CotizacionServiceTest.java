package com.mobilesco.mobilesco_back.modules.cotizacion.application.usecases;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.mobilesco.mobilesco_back.modules.cliente.domain.models.ClienteModel;
import com.mobilesco.mobilesco_back.modules.cliente.infrastructure.out.persistence.repositories.ClienteRepository;
import com.mobilesco.mobilesco_back.modules.cotizacion.domain.models.CotizacionModel;
import com.mobilesco.mobilesco_back.modules.cotizacion.domain.models.EstadoCotizacion;
import com.mobilesco.mobilesco_back.modules.cotizacion.infrastructure.in.api.dtos.CotizacionRequestDTO;
import com.mobilesco.mobilesco_back.modules.cotizacion.infrastructure.out.persistence.repositories.CotizacionRepository;
import com.mobilesco.mobilesco_back.modules.costoindirecto.domain.models.CifTarifaVersionModel;
import com.mobilesco.mobilesco_back.modules.costoindirecto.infrastructure.out.persistence.repositories.CifTarifaVersionRepository;
import com.mobilesco.mobilesco_back.modules.imagen.application.usecases.ImagenService;
import com.mobilesco.mobilesco_back.modules.producto.application.usecases.ProductoService;
import com.mobilesco.mobilesco_back.modules.producto.domain.models.ProductoModel;
import com.mobilesco.mobilesco_back.modules.producto.infrastructure.in.api.dtos.*;
import com.mobilesco.mobilesco_back.modules.producto.infrastructure.out.persistence.repositories.ProductoRepository;
import com.mobilesco.mobilesco_back.modules.shared.application.exceptions.ValidationException;

@ExtendWith(MockitoExtension.class)
class CotizacionServiceTest {
    @Mock CotizacionRepository cotizacionRepository;
    @Mock ClienteRepository clienteRepository;
    @Mock ProductoRepository productoRepository;
    @Mock ProductoService productoService;
    @Mock ImagenService imagenService;
    @Mock CifTarifaVersionRepository cifTarifaVersionRepository;
    CotizacionService service;

    @BeforeEach
    void setUp() {
        service = new CotizacionService(cotizacionRepository, clienteRepository, productoRepository,
                productoService, imagenService, cifTarifaVersionRepository);
    }

    @Test
    void creaCotizacionRecalculandoImportesEnServidor() {
        ClienteModel cliente = ClienteModel.builder().id(7L).nombre("Colegio Centro").activo(true).build();
        ProductoModel producto = ProductoModel.builder().id(9L).sku("ESC-001").nombre("Pupitre").activo(true).build();
        when(clienteRepository.findById(7L)).thenReturn(Optional.of(cliente));
        when(productoRepository.findById(9L)).thenReturn(Optional.of(producto));
        when(productoService.obtenerEstructuraCostos(9L)).thenReturn(costosCompletos());
        when(cifTarifaVersionRepository.save(any())).thenReturn(CifTarifaVersionModel.builder()
                .id(5L).anio(2026).mes(10).tasaMinuto(new BigDecimal("2.00000000")).build());
        doAnswer(inv -> {
            CotizacionModel c = inv.getArgument(0);
            c.setId(12L);
            return c;
        }).when(cotizacionRepository).saveAndFlush(any(CotizacionModel.class));
        when(cotizacionRepository.save(any(CotizacionModel.class))).thenAnswer(inv -> inv.getArgument(0));

        CotizacionRequestDTO dto = solicitud();
        dto.setFlete(new BigDecimal("10.00"));
        dto.setUnidadesFlete(3);
        var respuesta = service.crear(dto);

        assertEquals("COT-" + java.time.LocalDate.now().getYear() + "-00012", respuesta.getFolio());
        assertEquals(new BigDecimal("307.70"), respuesta.getSubtotalVenta());
        assertEquals(new BigDecimal("30.00"), respuesta.getFlete());
        assertEquals(3, respuesta.getUnidadesFlete());
        assertEquals(new BigDecimal("337.70"), respuesta.getSubtotalConFlete());
        assertEquals(new BigDecimal("391.73"), respuesta.getTotal());
        assertEquals(1, respuesta.getDetalles().size());
        assertEquals(5L, respuesta.getDetalles().get(0).getCifTarifaVersionId());
        assertEquals(new BigDecimal("10.00"), respuesta.getDetalles().get(0).getCostoCif());
        verify(cotizacionRepository).saveAndFlush(any(CotizacionModel.class));
    }

    @Test
    void rechazaCeroUnidadesDeFlete() {
        CotizacionRequestDTO dto = solicitud();
        dto.setClienteId(null);
        dto.setUnidadesFlete(0);

        ValidationException error = assertThrows(ValidationException.class, () -> service.crear(dto));

        assertTrue(error.getMessage().contains("unidades de flete"));
        verifyNoInteractions(cotizacionRepository);
    }

    @Test
    void rechazaVigenciaNulaAntesDeCalcularVencimiento() {
        CotizacionRequestDTO dto = solicitud();
        dto.setClienteId(null);
        dto.setVigenciaDias(null);

        ValidationException error = assertThrows(ValidationException.class, () -> service.crear(dto));

        assertTrue(error.getMessage().contains("vigencia"));
        verifyNoInteractions(cotizacionRepository);
    }

    @Test
    void impideCrearCotizacionYaAceptada() {
        CotizacionRequestDTO dto = solicitud();
        dto.setEstado(EstadoCotizacion.ACEPTADA);

        assertThrows(ValidationException.class, () -> service.crear(dto));

        verifyNoInteractions(cotizacionRepository);
    }

    @Test
    void impideEditarCotizacionAceptadaOCambiarEstadoDesdeEdicion() {
        var aceptada = CotizacionModel.builder().id(30L)
                .estado(EstadoCotizacion.ACEPTADA).build();
        var pendiente = CotizacionModel.builder().id(31L)
                .estado(EstadoCotizacion.PENDIENTE).build();
        when(cotizacionRepository.findByIdForUpdate(30L)).thenReturn(Optional.of(aceptada));
        when(cotizacionRepository.findByIdForUpdate(31L)).thenReturn(Optional.of(pendiente));

        assertThrows(ValidationException.class, () -> service.actualizar(30L, solicitud()));
        CotizacionRequestDTO dto = solicitud();
        dto.setEstado(EstadoCotizacion.COMPLETADA);
        assertThrows(ValidationException.class, () -> service.actualizar(31L, dto));

        verify(cotizacionRepository, never()).save(any());
    }

    @Test
    void completarSoloEsPosibleAlConvertirEnPedidoUOrden() {
        assertThrows(ValidationException.class, () -> service.cambiarEstado(30L, EstadoCotizacion.COMPLETADA));
        verifyNoInteractions(cotizacionRepository);
    }

    @Test
    void soloPermiteEliminarBorradores() {
        var borrador = CotizacionModel.builder().id(41L).estado(EstadoCotizacion.BORRADOR).build();
        var enviada = CotizacionModel.builder().id(42L).estado(EstadoCotizacion.ENVIADA).build();
        when(cotizacionRepository.findByIdForUpdate(41L)).thenReturn(Optional.of(borrador));
        when(cotizacionRepository.findByIdForUpdate(42L)).thenReturn(Optional.of(enviada));

        service.eliminar(41L);
        assertThrows(ValidationException.class, () -> service.eliminar(42L));

        verify(cotizacionRepository).delete(borrador);
        verify(cotizacionRepository, never()).delete(enviada);
    }

    @Test
    void impideRegresarABorradorDespuesDeEmitir() {
        var pendiente = CotizacionModel.builder().id(43L).estado(EstadoCotizacion.PENDIENTE).build();
        when(cotizacionRepository.findByIdForUpdate(43L)).thenReturn(Optional.of(pendiente));

        assertThrows(ValidationException.class, () -> service.cambiarEstado(43L, EstadoCotizacion.BORRADOR));

        verify(cotizacionRepository, never()).save(any());
    }

    @Test
    void soloAsociaClienteAPedidoDeCotizacionAceptadaSinCliente() {
        var pendiente = CotizacionModel.builder().id(44L).estado(EstadoCotizacion.PENDIENTE).build();
        when(cotizacionRepository.findByIdForUpdate(44L)).thenReturn(Optional.of(pendiente));

        assertThrows(ValidationException.class, () -> service.asociarClienteParaPedido(44L, 7L));

        verifyNoInteractions(clienteRepository);
        verify(cotizacionRepository, never()).save(any());
    }

    @Test
    void rechazaProductoSinEsquemaCompletoDeCostos() {
        ClienteModel cliente = ClienteModel.builder().id(7L).nombre("Colegio Centro").activo(true).build();
        ProductoModel producto = ProductoModel.builder().id(9L).sku("ESC-001").nombre("Pupitre").activo(true).build();
        when(clienteRepository.findById(7L)).thenReturn(Optional.of(cliente));
        when(productoRepository.findById(9L)).thenReturn(Optional.of(producto));
        when(productoService.obtenerEstructuraCostos(9L)).thenReturn(ProductoEstructuraCostosDTO.builder()
                .costoTotal(0.0).insumos(List.of()).operaciones(List.of()).build());

        ValidationException error = assertThrows(ValidationException.class, () -> service.crear(solicitud()));

        assertTrue(error.getMessage().contains("insumos"));
        assertTrue(error.getMessage().contains("operaciones"));
        verify(cotizacionRepository, never()).save(any());
    }

    @Test
    void costoDeInsumoSinCompraRecienteSoloAvisaYNoImpideCotizar() {
        ProductoModel producto = ProductoModel.builder().id(9L).sku("ESC-001").nombre("Pupitre").activo(true).build();
        ProductoEstructuraCostosDTO costos = costosCompletos();
        costos.getInsumos().get(0).setFechaCostoCotizacion(java.time.LocalDateTime.now().minusDays(91));
        when(productoService.obtenerEstructuraCostos(9L)).thenReturn(costos);

        var evaluado = service.evaluarCotizable(producto);

        assertTrue(evaluado.isCotizable());
        assertTrue(evaluado.getFaltantes().isEmpty());
        assertEquals(1, evaluado.getAvisos().size());
        assertTrue(evaluado.getAvisos().get(0).contains("sin compra en los últimos 90 días"));
    }

    @Test
    void costoDeInsumoConCompraRecienteNoGeneraAvisos() {
        ProductoEstructuraCostosDTO costos = costosCompletos();
        costos.getInsumos().get(0).setFechaCostoCotizacion(java.time.LocalDateTime.now().minusDays(5));

        assertTrue(service.avisosCosto(costos).isEmpty());
    }

    @Test
    void permiteCrearCotizacionSinClienteComoPublicoGeneral() {
        ProductoModel producto = ProductoModel.builder().id(9L).sku("ESC-001").nombre("Pupitre").activo(true).build();
        when(productoRepository.findById(9L)).thenReturn(Optional.of(producto));
        when(productoService.obtenerEstructuraCostos(9L)).thenReturn(costosCompletos());
        doAnswer(inv -> {
            CotizacionModel c = inv.getArgument(0);
            c.setId(13L);
            return c;
        }).when(cotizacionRepository).saveAndFlush(any(CotizacionModel.class));
        when(cotizacionRepository.save(any(CotizacionModel.class))).thenAnswer(inv -> inv.getArgument(0));
        CotizacionRequestDTO dto = solicitud();
        dto.setClienteId(null);

        var respuesta = service.crear(dto);

        assertNull(respuesta.getClienteId());
        assertEquals("Público general", respuesta.getClienteNombre());
        verify(clienteRepository, never()).findById(any());
    }

    @Test
    void calculaUtilidadPorProductoCuandoLaCotizacionVieneDeCotizacionRapida() {
        ProductoModel producto = ProductoModel.builder().id(9L).sku("ESC-001").nombre("Pupitre").activo(true).build();
        when(productoRepository.findById(9L)).thenReturn(Optional.of(producto));
        when(productoService.obtenerEstructuraCostos(9L)).thenReturn(costosCompletos());
        doAnswer(inv -> {
            CotizacionModel c = inv.getArgument(0);
            c.setId(14L);
            return c;
        }).when(cotizacionRepository).saveAndFlush(any(CotizacionModel.class));
        when(cotizacionRepository.save(any(CotizacionModel.class))).thenAnswer(inv -> inv.getArgument(0));

        CotizacionRequestDTO dto = solicitud();
        dto.setClienteId(null);
        dto.setMargenPorcentaje(null);
        dto.getDetalles().get(0).setUtilidadPorcentaje(new BigDecimal("50"));

        var respuesta = service.crear(dto);

        assertEquals(new BigDecimal("150.00"), respuesta.getDetalles().get(0).getPrecioUnitario());
        assertEquals(new BigDecimal("50.00"), respuesta.getDetalles().get(0).getUtilidadPorcentaje());
        assertNull(respuesta.getMargenPorcentaje());
    }

    @Test
    void buscarProductosMantieneLosIncompletosComoNoCotizables() {
        ProductoModel producto = ProductoModel.builder()
                .id(9L)
                .sku("ESC-001")
                .nombre("Pupitre")
                .activo(true)
                .build();
        when(productoRepository.buscarActivosParaCotizacion()).thenReturn(List.of(producto));
        when(productoService.obtenerEstructuraCostos(9L))
                .thenThrow(new ValidationException("No cotizable: falta operaciones"));

        var resultados = service.buscarProductos("Pupitre", null);

        assertEquals(1, resultados.size());
        assertFalse(resultados.get(0).isCotizable());
        assertTrue(resultados.get(0).getFaltantes().get(0).contains("operaciones"));
    }

    @Test
    void obtieneLaVarianteExactaDelCatalogoParaCotizar() {
        ProductoModel producto = ProductoModel.builder().id(9L).sku("ESC-001-ROJO")
                .nombre("Pupitre rojo").activo(true).build();
        when(productoRepository.findById(9L)).thenReturn(Optional.of(producto));
        when(productoService.obtenerEstructuraCostos(9L)).thenReturn(costosCompletos());

        var resultado = service.obtenerProductoCotizable(9L);

        assertEquals(9L, resultado.getId());
        assertEquals("ESC-001-ROJO", resultado.getSku());
        assertTrue(resultado.isCotizable());
        assertEquals(new BigDecimal("100.00"), resultado.getCostoTotal());
        verify(productoRepository, never()).buscarActivosParaCotizacion();
    }

    @Test
    void permiteCotizarConOperacionesEnCeroMinutosSiHayManoDeObra() {
        assertTrue(cotizableConOperaciones(operacion(5.0, 10.0), operacion(0.0, 10.0)));
        assertFalse(cotizableConOperaciones(operacion(0.0, 10.0)));
        assertFalse(cotizableConOperaciones(operacion(5.0, 10.0), operacion(5.0, 0.0)));
    }

    private boolean cotizableConOperaciones(ProductoOperacionResponseDTO... operaciones) {
        ProductoModel producto = ProductoModel.builder().id(9L).sku("MESA").nombre("Mesa").activo(true).build();
        when(productoRepository.findById(9L)).thenReturn(Optional.of(producto));
        ProductoEstructuraCostosDTO costos = costosCompletos();
        costos.setOperaciones(List.of(operaciones));
        when(productoService.obtenerEstructuraCostos(9L)).thenReturn(costos);
        return service.obtenerProductoCotizable(9L).isCotizable();
    }

    private ProductoOperacionResponseDTO operacion(double minutos, double costoMinuto) {
        return ProductoOperacionResponseDTO.builder().cantidad(1).tiempoTotal(minutos)
                .costoMinutoOperacion(costoMinuto).importeActividad(minutos * costoMinuto).build();
    }

    @Test
    void impideCotizarUnaVarianteInactivaDelCatalogo() {
        ProductoModel producto = ProductoModel.builder().id(9L).sku("ESC-001")
                .nombre("Pupitre").activo(false).build();
        when(productoRepository.findById(9L)).thenReturn(Optional.of(producto));

        ValidationException error = assertThrows(ValidationException.class,
                () -> service.obtenerProductoCotizable(9L));

        assertTrue(error.getMessage().contains("inactivo"));
        verifyNoInteractions(productoService);
    }

    @Test
    void descuentoQueEliminaLaUtilidadSoloPuedeGuardarseComoBorrador() {
        ProductoModel producto = ProductoModel.builder().id(9L).sku("ESC-001").nombre("Pupitre").activo(true).build();
        when(productoRepository.findById(9L)).thenReturn(Optional.of(producto));
        when(productoService.obtenerEstructuraCostos(9L)).thenReturn(costosCompletos());
        CotizacionRequestDTO dto = solicitud();
        dto.setClienteId(null);
        dto.setDescuentoPorcentaje(new BigDecimal("40"));

        ValidationException error = assertThrows(ValidationException.class, () -> service.crear(dto));
        assertTrue(error.getMessage().contains("sin utilidad"));
        verify(cotizacionRepository, never()).saveAndFlush(any());
    }

    private CotizacionRequestDTO solicitud() {
        CotizacionRequestDTO dto = new CotizacionRequestDTO();
        dto.setClienteId(7L);
        dto.setMargenPorcentaje(new BigDecimal("35"));
        dto.setDescuentoPorcentaje(BigDecimal.ZERO);
        dto.setFlete(BigDecimal.ZERO);
        dto.setIvaPorcentaje(new BigDecimal("16"));
        CotizacionRequestDTO.DetalleRequest detalle = new CotizacionRequestDTO.DetalleRequest();
        detalle.setProductoId(9L);
        detalle.setCantidad(2);
        dto.setDetalles(List.of(detalle));
        return dto;
    }

    private ProductoEstructuraCostosDTO costosCompletos() {
        return ProductoEstructuraCostosDTO.builder()
                .costoTotal(100.0)
                .costoInsumosConDesperdicio(40.0)
                .costoOperaciones(50.0)
                .cifMensual(1000.0)
                .minutosProductivosMes(500.0)
                .costoCif(10.0)
                .tasaCifMinuto(2.0)
                .configuracionCifId(1L)
                .insumos(List.of(ProductoInsumoResponseDTO.builder()
                        .cantidad(2.0).costoUnitario(20.0)
                        .fechaCostoCotizacion(java.time.LocalDateTime.now()).build()))
                .operaciones(List.of(ProductoOperacionResponseDTO.builder()
                        .cantidad(1).tiempoTotal(5.0).costoMinutoOperacion(10.0).importeActividad(50.0).build()))
                .build();
    }
}
