package com.mobilesco.mobilesco_back.modules.ordenproduccion.application.usecases;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.*;
import org.mockito.junit.jupiter.MockitoExtension;

import com.mobilesco.mobilesco_back.modules.centrotrabajo.domain.models.CentroTrabajoModel;
import com.mobilesco.mobilesco_back.modules.areatrabajo.domain.models.AreaTrabajoModel;
import com.mobilesco.mobilesco_back.modules.cotizacion.domain.models.*;
import com.mobilesco.mobilesco_back.modules.cotizacion.infrastructure.out.persistence.repositories.CotizacionRepository;
import com.mobilesco.mobilesco_back.modules.insumo.application.usecases.StockMinimoNotificacionService;
import com.mobilesco.mobilesco_back.modules.insumo.domain.models.InsumoModel;
import com.mobilesco.mobilesco_back.modules.insumo.infrastructure.out.persistence.repositories.InsumoRepository;
import com.mobilesco.mobilesco_back.modules.kardex.application.usecases.KardexService;
import com.mobilesco.mobilesco_back.modules.operacion.domain.models.OperacionModel;
import com.mobilesco.mobilesco_back.modules.ordenproduccion.domain.models.*;
import com.mobilesco.mobilesco_back.modules.ordenproduccion.infrastructure.in.api.dtos.OrdenProduccionAccionesDTO.Conversion;
import com.mobilesco.mobilesco_back.modules.ordenproduccion.infrastructure.in.api.dtos.OrdenProduccionAccionesDTO.Cancelacion;
import com.mobilesco.mobilesco_back.modules.ordenproduccion.infrastructure.in.api.dtos.OrdenProduccionAccionesDTO.Surtido;
import com.mobilesco.mobilesco_back.modules.ordenproduccion.infrastructure.in.api.dtos.OrdenProduccionRequestDTO;
import com.mobilesco.mobilesco_back.modules.ordenproduccion.infrastructure.out.persistence.repositories.*;
import com.mobilesco.mobilesco_back.modules.producto.domain.models.*;
import com.mobilesco.mobilesco_back.modules.producto.infrastructure.out.persistence.repositories.*;
import com.mobilesco.mobilesco_back.modules.salidainsumo.infrastructure.out.persistence.repositories.*;
import com.mobilesco.mobilesco_back.modules.salidainsumo.domain.models.SalidaInsumoModel;
import com.mobilesco.mobilesco_back.modules.cliente.infrastructure.out.persistence.repositories.ClienteRepository;
import com.mobilesco.mobilesco_back.modules.shared.application.exceptions.ValidationException;
import com.mobilesco.mobilesco_back.modules.unidadmedida.domain.models.UnidadMedidaModel;

@ExtendWith(MockitoExtension.class)
class OrdenProduccionServiceTest {
    @Mock OrdenProduccionRepository ordenRepository; @Mock OrdenProduccionOperacionRepository ordenOperacionRepository;
    @Mock OrdenProduccionAvanceRepository avanceRepository; @Mock ProductoRepository productoRepository;
    @Mock ProductoInsumoRepository productoInsumoRepository; @Mock ProductoOperacionRepository productoOperacionRepository;
    @Mock ClienteRepository clienteRepository; @Mock CotizacionRepository cotizacionRepository; @Mock InsumoRepository insumoRepository;
    @Mock SalidaInsumoRepository salidaRepository; @Mock DetalleSalidaInsumoRepository detalleSalidaRepository;
    @Mock KardexService kardexService; @Mock StockMinimoNotificacionService stockMinimoNotificacionService;
    @Mock TrabajoAreaService trabajoAreaService;
    @InjectMocks OrdenProduccionService service;

    @BeforeEach void savesReturnEntity(){ lenient().when(ordenRepository.save(any())).thenAnswer(i->i.getArgument(0)); }

    @Test void creaOrdenConFolioTemporalCompatibleConLaColumna(){
        var producto=ProductoModel.builder().id(10L).sku("P-01").nombre("Producto").activo(true).build();
        var partida=new OrdenProduccionRequestDTO.Partida();
        partida.setProductoId(10L); partida.setCantidad(BigDecimal.ONE);
        var request=new OrdenProduccionRequestDTO(); request.setPartidas(List.of(partida));
        when(productoRepository.findById(10L)).thenReturn(Optional.of(producto));
        doAnswer(invocacion->{
            OrdenProduccionModel orden=invocacion.getArgument(0);
            assertThat(orden.getFolio()).startsWith("TMP").hasSizeLessThanOrEqualTo(30);
            orden.setId(123L);
            return orden;
        }).when(ordenRepository).saveAndFlush(any());

        var respuesta=service.crear(request,"user@test.mx");

        assertThat(respuesta.getFolio()).isEqualTo("OP-"+LocalDate.now().getYear()+"-00123");
    }

    @Test void colorDeEstructuraUsaNegroPorDefectoYRespetaElCapturado(){
        var silla=ProductoModel.builder().id(10L).sku("SP-01").nombre("Silla profesional").activo(true).build();
        var mesa=ProductoModel.builder().id(11L).sku("MM-01").nombre("Mesa maestro").activo(true).build();
        var conColor=new OrdenProduccionRequestDTO.Partida();
        conColor.setProductoId(10L); conColor.setCantidad(BigDecimal.TEN); conColor.setColorEstructura("  gris ");
        var sinColor=new OrdenProduccionRequestDTO.Partida();
        sinColor.setProductoId(11L); sinColor.setCantidad(BigDecimal.ONE);
        var request=new OrdenProduccionRequestDTO(); request.setPartidas(List.of(conColor,sinColor));
        when(productoRepository.findById(10L)).thenReturn(Optional.of(silla));
        when(productoRepository.findById(11L)).thenReturn(Optional.of(mesa));
        doAnswer(i->{ OrdenProduccionModel o=i.getArgument(0); o.setId(1L); return o; }).when(ordenRepository).saveAndFlush(any());

        var partidas=service.crear(request,"user@test.mx").getPartidas();

        assertThat(partidas).extracting("sku","colorEstructura").containsExactly(tuple("SP-01","GRIS"),tuple("MM-01","NEGRO"));
    }

    @Test void rechazaCotizacionQueNoEstaAceptada(){
        var cot=CotizacionModel.builder().id(7L).estado(EstadoCotizacion.ENVIADA).build();
        when(cotizacionRepository.findByIdForUpdate(7L)).thenReturn(Optional.of(cot));
        assertThatThrownBy(()->service.convertirCotizacion(7L,new Conversion(),"user@test.mx"))
            .isInstanceOf(ValidationException.class).hasMessageContaining("aceptada");
        verify(ordenRepository,never()).save(any());
    }

    @Test void evitaConvertirDosVecesLaMismaCotizacion(){
        var cot=CotizacionModel.builder().id(7L).estado(EstadoCotizacion.ACEPTADA).build();
        when(cotizacionRepository.findByIdForUpdate(7L)).thenReturn(Optional.of(cot)); when(ordenRepository.existsByCotizacionId(7L)).thenReturn(true);
        assertThatThrownBy(()->service.convertirCotizacion(7L,new Conversion(),"user@test.mx"))
            .isInstanceOf(ValidationException.class).hasMessageContaining("ya tiene");
    }

    @Test void liberarCongelaYConsolidaBomConDesperdicio(){
        var unidad=new UnidadMedidaModel(); unidad.setSimbolo("m");
        var insumo=InsumoModel.builder().id(20L).codigo("TUBO").nombre("Tubo").unidadMedida(unidad).stockActual(10d).stockApartado(0d).build();
        var producto=ProductoModel.builder().id(10L).sku("P-01").nombre("Producto").activo(true).build();
        var area=new AreaTrabajoModel(); area.setId(3L); area.setNombre("Herrería"); area.setActivo(true);
        var centro=CentroTrabajoModel.builder().id(30L).nombre("Corte").areaTrabajo(area).build();
        var operacion=OperacionModel.builder().id(40L).codigo("COR").nombre("Cortar").tiempoOperacion(5d).centroTrabajo(centro).build();
        var bom=ProductoInsumoModel.builder().producto(producto).insumo(insumo).cantidad(10d).desperdicioPorcentaje(10d).build();
        var ruta=ProductoOperacionModel.builder().producto(producto).operacion(operacion).cantidad(2).orden(1).activo(true).build();
        var orden=OrdenProduccionModel.builder().id(1L).folio("OP-2026-00001").origen(OrigenOrdenProduccion.MANUAL)
            .estado(EstadoOrdenProduccion.BORRADOR).creadoPor("u").actualizadoPor("u").build();
        orden.getDetalles().add(OrdenProduccionDetalleModel.builder().id(2L).orden(orden).producto(producto).skuSnapshot("P-01")
            .nombreSnapshot("Producto").cantidadPlaneada(new BigDecimal("2.000")).cantidadTerminada(BigDecimal.ZERO).build());
        when(ordenRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(orden));
        when(productoInsumoRepository.findByProductoId(10L)).thenReturn(List.of(bom));
        when(productoOperacionRepository.findByProductoIdOrderByOrdenAsc(10L)).thenReturn(List.of(ruta));
        when(insumoRepository.findByIdForUpdate(20L)).thenReturn(Optional.of(insumo));

        var response=service.liberar(1L,"supervisor@test.mx");

        assertThat(response.getEstado()).isEqualTo("LIBERADA");
        assertThat(response.getInsumos()).singleElement().satisfies(i->assertThat(i.getRequerido()).isEqualByComparingTo("22.0000"));
        assertThat(response.getInsumos()).singleElement().satisfies(i->{
            assertThat(i.getApartado()).isEqualByComparingTo("10.0000");
            assertThat(i.getPorApartar()).isEqualByComparingTo("12.0000");
            assertThat(i.isFaltante()).isTrue();
        });
        assertThat(insumo.getStockActual()).isEqualTo(10d);
        assertThat(insumo.getStockApartado()).isEqualTo(10d);
        assertThat(response.getOperaciones()).singleElement().satisfies(o->{assertThat(o.getRepeticionesPlaneadas()).isEqualTo(4);assertThat(o.getTiempoPlaneado()).isEqualByComparingTo("20.000");});
    }

    @Test void reintentoDeSurtidoNoConsumeDosVecesYRechazaCambioDeDatos(){
        var unidad=new UnidadMedidaModel(); unidad.setSimbolo("pza");
        var insumo=InsumoModel.builder().id(20L).codigo("INS-20").nombre("Insumo")
            .unidadMedida(unidad).stockActual(10d).stockApartado(4d).build();
        var orden=OrdenProduccionModel.builder().id(1L).folio("OP-2026-00001")
            .origen(OrigenOrdenProduccion.MANUAL).estado(EstadoOrdenProduccion.LIBERADA)
            .creadoPor("u").actualizadoPor("u").build();
        var necesidad=OrdenProduccionInsumoModel.builder().id(3L).orden(orden).insumo(insumo)
            .codigoSnapshot("INS-20").nombreSnapshot("Insumo").unidadSnapshot("pza")
            .cantidadRequerida(new BigDecimal("4.0000"))
            .cantidadSurtida(new BigDecimal("0.0000"))
            .cantidadApartada(new BigDecimal("4.0000")).build();
        orden.getInsumos().add(necesidad);
        when(ordenRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(orden));
        when(insumoRepository.findByIdForUpdate(20L)).thenReturn(Optional.of(insumo));
        var salidaGuardada=new java.util.concurrent.atomic.AtomicReference<SalidaInsumoModel>();
        when(salidaRepository.findBySolicitudId(any())).thenAnswer(i->Optional.ofNullable(salidaGuardada.get()));
        when(salidaRepository.saveAndFlush(any())).thenAnswer(i->{
            SalidaInsumoModel salida=i.getArgument(0); salida.setId(9L); salidaGuardada.set(salida); return salida;
        });
        String solicitudId=UUID.randomUUID().toString();
        var request=surtido(solicitudId,"2.0000");

        service.surtir(1L,request,"u");
        service.surtir(1L,request,"u");

        assertThat(insumo.getStockActual()).isEqualTo(8d);
        assertThat(necesidad.getCantidadSurtida()).isEqualByComparingTo("2.0000");
        verify(kardexService,times(1)).registrarSalidaProduccion(eq(20L),eq(2d),eq(0d),eq(1L),
            eq("OP-2026-00001"),isNull(),eq(10d),eq(8d),eq(9L));
        assertThatThrownBy(()->service.surtir(1L,surtido(solicitudId,"1.0000"),"u"))
            .isInstanceOf(ValidationException.class).hasMessageContaining("otros datos");
    }

    private Surtido surtido(String solicitudId,String cantidad){
        var item=new com.mobilesco.mobilesco_back.modules.ordenproduccion.infrastructure.in.api.dtos.OrdenProduccionAccionesDTO.Insumo();
        item.setInsumoId(20L); item.setCantidad(new BigDecimal(cantidad));
        var request=new Surtido(); request.setSolicitudId(solicitudId); request.setInsumos(List.of(item));
        return request;
    }

    @Test void cancelarLiberaApartadosUnaVezSinDevolverMaterialConsumido(){
        var unidad=new UnidadMedidaModel(); unidad.setSimbolo("pza");
        var insumo=InsumoModel.builder().id(20L).codigo("INS-20").nombre("Insumo")
            .unidadMedida(unidad).stockActual(8d).stockApartado(2d).build();
        var orden=OrdenProduccionModel.builder().id(1L).folio("OP-2026-00001")
            .origen(OrigenOrdenProduccion.MANUAL).estado(EstadoOrdenProduccion.EN_PROCESO)
            .creadoPor("u").actualizadoPor("u").build();
        orden.getInsumos().add(OrdenProduccionInsumoModel.builder().id(3L).orden(orden).insumo(insumo)
            .codigoSnapshot("INS-20").nombreSnapshot("Insumo").unidadSnapshot("pza")
            .cantidadRequerida(new BigDecimal("4.0000"))
            .cantidadSurtida(new BigDecimal("2.0000"))
            .cantidadApartada(new BigDecimal("2.0000")).build());
        when(ordenRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(orden));
        when(insumoRepository.findByIdForUpdate(20L)).thenReturn(Optional.of(insumo));
        var cancelacion=new Cancelacion(); cancelacion.setMotivo("Pedido cancelado");

        service.cancelar(1L,cancelacion,"u");
        assertThatThrownBy(()->service.cancelar(1L,cancelacion,"u"))
            .isInstanceOf(ValidationException.class).hasMessageContaining("ya no admite cambios");

        assertThat(orden.getEstado()).isEqualTo(EstadoOrdenProduccion.CANCELADA);
        assertThat(insumo.getStockApartado()).isEqualTo(0d);
        assertThat(insumo.getStockActual()).isEqualTo(8d);
        verify(insumoRepository,times(1)).save(insumo);
        verifyNoInteractions(kardexService);
    }
}
