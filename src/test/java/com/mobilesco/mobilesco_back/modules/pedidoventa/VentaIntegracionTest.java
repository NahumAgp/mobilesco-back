package com.mobilesco.mobilesco_back.modules.pedidoventa;

import static org.assertj.core.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

import com.mobilesco.mobilesco_back.modules.pedidoventa.application.usecases.*;
import com.mobilesco.mobilesco_back.modules.pedidoventa.domain.models.*;
import com.mobilesco.mobilesco_back.modules.pedidoventa.infrastructure.in.api.dtos.VentaDTO.*;
import com.mobilesco.mobilesco_back.modules.pedidoventa.infrastructure.out.persistence.repositories.PedidoVentaRepository;
import com.mobilesco.mobilesco_back.modules.producto.domain.models.ProductoModel;
import com.mobilesco.mobilesco_back.modules.producto.infrastructure.out.persistence.repositories.ProductoRepository;
import com.mobilesco.mobilesco_back.modules.productoterminado.domain.models.InventarioProductoTerminadoModel;
import com.mobilesco.mobilesco_back.modules.productoterminado.infrastructure.out.persistence.repositories.InventarioProductoTerminadoRepository;
import com.mobilesco.mobilesco_back.modules.shared.application.exceptions.ValidationException;

/** Cobros y entregas de una venta contra el esquema real (migraciones en H2 modo MySQL). */
@SpringBootTest
@ActiveProfiles("test")
@Transactional
class VentaIntegracionTest {
    private static final String VENDEDOR = "vendedor@mobilesco.test";
    private static final LocalDate HOY = LocalDate.now(ZoneId.of("America/Mexico_City"));

    @Autowired VentaService ventas;
    @Autowired PedidoVentaService pedidos;
    @Autowired PedidoVentaRepository pedidoRepository;
    @Autowired ProductoRepository productoRepository;
    @Autowired InventarioProductoTerminadoRepository inventarioRepository;
    @Autowired WebApplicationContext context;

    private PedidoVentaModel venta;
    private ProductoModel producto;

    @BeforeEach
    void datos() {
        String clave = UUID.randomUUID().toString().substring(0, 8);
        producto = productoRepository.saveAndFlush(ProductoModel.builder().sku("V-" + clave).nombre("Silla " + clave).activo(true).build());
        inventarioRepository.saveAndFlush(InventarioProductoTerminadoModel.builder().producto(producto).color("NEGRO")
                .existencia(new BigDecimal("5.000")).reservado(new BigDecimal("3.000")).build());
        venta = PedidoVentaModel.builder().folio("PV-" + clave).estado(EstadoPedidoVenta.EN_PRODUCCION).fechaPedido(HOY)
                .total(new BigDecimal("1000.00")).creadoPor(VENDEDOR).actualizadoPor(VENDEDOR).detalles(new ArrayList<>()).build();
        venta.getDetalles().add(PedidoVentaDetalleModel.builder().pedido(venta).producto(producto).skuSnapshot(producto.getSku())
                .nombreSnapshot(producto.getNombre()).cantidadSolicitada(new BigDecimal("4")).cantidadProducida(BigDecimal.ZERO)
                .cantidadReservada(new BigDecimal("3")).cantidadEntregada(BigDecimal.ZERO)
                .precioUnitario(new BigDecimal("250")).importe(new BigDecimal("1000")).build());
        venta = pedidoRepository.saveAndFlush(venta);
    }

    private NuevoPago pago(String solicitud, String monto) {
        return new NuevoPago(solicitud, TipoPagoVenta.ANTICIPO, HOY, new BigDecimal(monto), "Transferencia", null, null);
    }

    private NuevaEntrega entrega(String cantidad) {
        return new NuevaEntrega(List.of(new NuevaEntrega.Partida(venta.getDetalles().get(0).getId(), new BigDecimal(cantidad))));
    }

    private long conCobro(String cobro) {
        return pedidos.listar(null, venta.getFolio(), HOY, HOY, cobro, PageRequest.of(0, 10)).getTotalElements();
    }

    @Test
    void anticipoYPagosBajanElSaldoHastaLiquidar() {
        assertThat(conCobro("PENDIENTE")).isOne();
        var cuenta = ventas.registrarPago(venta.getId(), pago("a", "400.00"), VENDEDOR);
        assertThat(cuenta.cobro().estado()).isEqualTo("PARCIAL");
        assertThat(cuenta.cobro().saldo()).isEqualByComparingTo("600");
        assertThatThrownBy(() -> ventas.registrarPago(venta.getId(), pago("b", "600.01"), VENDEDOR))
                .isInstanceOf(ValidationException.class).hasMessageContaining("600.00");
        assertThat(ventas.registrarPago(venta.getId(), pago("c", "600.00"), VENDEDOR).cobro().estado()).isEqualTo("PAGADA");
        assertThat(conCobro("PAGADA")).isOne();
        assertThat(conCobro("PENDIENTE")).isZero();
    }

    @Test
    void repetirLaMismaSolicitudNoDuplicaElPago() {
        ventas.registrarPago(venta.getId(), pago("a", "400.00"), VENDEDOR);
        assertThat(ventas.registrarPago(venta.getId(), pago("a", "400.00"), VENDEDOR).pagos()).hasSize(1);
    }

    @Test
    void anularUnPagoDevuelveElSaldoYConservaElRegistro() {
        Long pagoId = ventas.registrarPago(venta.getId(), pago("a", "400.00"), VENDEDOR).pagos().get(0).id();
        var cuenta = ventas.anularPago(venta.getId(), pagoId, "Monto equivocado", VENDEDOR);
        assertThat(cuenta.cobro().saldo()).isEqualByComparingTo("1000");
        assertThat(cuenta.pagos()).singleElement().satisfies(p -> assertThat(p.motivoAnulacion()).isEqualTo("Monto equivocado"));
        assertThatThrownBy(() -> ventas.anularPago(venta.getId(), pagoId, "Otra vez", VENDEDOR)).hasMessageContaining("ya estaba anulado");
    }

    @Test
    void laVentaConFechaLimitePasadaApareceVencida() {
        BigDecimal antes = ventas.resumen(HOY, HOY).vencido();
        assertThat(ventas.cambiarFechaLimite(venta.getId(), HOY.minusDays(1), VENDEDOR).cobro().estado()).isEqualTo("VENCIDA");
        assertThat(conCobro("VENCIDA")).isOne();
        var resumen = ventas.resumen(HOY, HOY);
        assertThat(resumen.vencido().subtract(antes)).isEqualByComparingTo("1000");
        assertThat(resumen.vendedores()).anySatisfy(v -> assertThat(v.nombre()).isEqualTo(VENDEDOR));
    }

    @Test
    void soloEntregaPiezasListasYDescuentaLaExistencia() {
        assertThatThrownBy(() -> pedidos.entregar(venta.getId(), entrega("4"), VENDEDOR)).hasMessageContaining("Piezas listas");
        assertThat(pedidos.entregar(venta.getId(), entrega("3"), VENDEDOR).getEstado()).isEqualTo("PARCIALMENTE_ENTREGADO");
        var inventario = inventarioRepository.findForUpdate(producto.getId(), "NEGRO").orElseThrow();
        assertThat(inventario.getExistencia()).isEqualByComparingTo("2");
        assertThat(inventario.getReservado()).isZero();
        assertThat(ventas.entregas(venta.getId())).singleElement().satisfies(e -> assertThat(e.cantidad()).isEqualByComparingTo("3"));

        venta.getDetalles().get(0).setCantidadReservada(BigDecimal.ONE);
        assertThat(pedidos.entregar(venta.getId(), entrega("1"), VENDEDOR).getEstado()).isEqualTo("ENTREGADO");
    }

    @Test
    void cobrosYEntregasRespetanPermisos() throws Exception {
        var mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        var verVentas = user(VENDEDOR).authorities(() -> "VIEW_SALES_ORDERS");
        var verCobros = user(VENDEDOR).authorities(() -> "VIEW_SALES_ORDERS", () -> "VIEW_ACCOUNTS_RECEIVABLE");
        mvc.perform(get("/api/v1/pedidos-venta/" + venta.getId()).with(verVentas))
                .andExpect(status().isOk()).andExpect(jsonPath("$.cobro").isEmpty());
        mvc.perform(get("/api/v1/pedidos-venta/" + venta.getId()).with(verCobros))
                .andExpect(status().isOk()).andExpect(jsonPath("$.cobro.saldo").value(1000.0));
        mvc.perform(get("/api/v1/cuentas-por-cobrar/resumen").with(verVentas)).andExpect(status().isForbidden());
        mvc.perform(post("/api/v1/cuentas-por-cobrar/" + venta.getId() + "/pagos").with(csrf()).with(verCobros)
                .contentType(MediaType.APPLICATION_JSON).content("{}")).andExpect(status().isForbidden());
        String cuerpo = "{\"partidas\":[{\"detalleId\":" + venta.getDetalles().get(0).getId() + ",\"cantidad\":1}]}";
        mvc.perform(post("/api/v1/pedidos-venta/" + venta.getId() + "/entregas").with(csrf()).with(verVentas)
                .contentType(MediaType.APPLICATION_JSON).content(cuerpo)).andExpect(status().isForbidden());
        mvc.perform(post("/api/v1/pedidos-venta/" + venta.getId() + "/entregas").with(csrf())
                .with(user(VENDEDOR).authorities(() -> "VIEW_SALES_ORDERS", () -> "ACTION_SALES_DELIVERIES"))
                .contentType(MediaType.APPLICATION_JSON).content(cuerpo))
                .andExpect(status().isOk()).andExpect(jsonPath("$.estado").value("PARCIALMENTE_ENTREGADO"));
    }

    @Test
    void formatosMembretadosGuardanFolioDisenoYEscaneo() throws Exception {
        var mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        var ver = user(VENDEDOR).authorities(() -> "VIEW_SALES_ORDERS");
        var editar = user(VENDEDOR).authorities(() -> "VIEW_SALES_ORDERS", () -> "ACTION_SALES_ORDERS_EDIT");
        String base = "/api/v1/pedidos-venta/formatos";
        String folios = "/api/v1/pedidos-venta/" + venta.getId() + "/folios-hoja";

        mvc.perform(put(base + "/PEDIDO/folio").with(csrf()).with(ver).contentType(MediaType.APPLICATION_JSON)
                .content("{\"folio\":\"0808\"}")).andExpect(status().isForbidden());
        mvc.perform(put(base + "/PEDIDO/folio").with(csrf()).with(editar).contentType(MediaType.APPLICATION_JSON)
                .content("{\"folio\":\"0808\"}")).andExpect(status().isOk());
        mvc.perform(post(folios).with(csrf()).with(ver).contentType(MediaType.APPLICATION_JSON)
                .content("{\"tipo\":\"PEDIDO\",\"folio\":\"0808\",\"hojas\":2}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$[1].folio").value("0809"));
        mvc.perform(get(folios).with(ver)).andExpect(status().isOk()).andExpect(jsonPath("$.siguientes.PEDIDO").value("0810"));

        mvc.perform(put(base + "/PEDIDO/diseno").with(csrf()).with(editar).contentType(MediaType.APPLICATION_JSON)
                .content("{\"diseno\":\"no es json\"}")).andExpect(status().isBadRequest());
        mvc.perform(put(base + "/PEDIDO/diseno").with(csrf()).with(editar).contentType(MediaType.APPLICATION_JSON)
                .content("{\"diseno\":\"{\\\"campos\\\":{}}\"}")).andExpect(status().isNoContent());

        var png = new java.io.ByteArrayOutputStream();
        javax.imageio.ImageIO.write(new java.awt.image.BufferedImage(20, 30, java.awt.image.BufferedImage.TYPE_INT_RGB), "png", png);
        mvc.perform(multipart(org.springframework.http.HttpMethod.PUT, base + "/PEDIDO/fondo")
                .file(new org.springframework.mock.web.MockMultipartFile("archivo", "hoja.png", "image/png", png.toByteArray()))
                .with(csrf()).with(editar)).andExpect(status().isNoContent());
        mvc.perform(multipart(org.springframework.http.HttpMethod.PUT, base + "/PEDIDO/fondo")
                .file(new org.springframework.mock.web.MockMultipartFile("archivo", "hoja.png", "image/png", "texto".getBytes()))
                .with(csrf()).with(editar)).andExpect(status().isBadRequest());
        mvc.perform(get(base + "/PEDIDO/fondo").with(ver)).andExpect(status().isOk()).andExpect(content().contentType("image/png"));
        mvc.perform(get(base).with(ver)).andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.tipo=='PEDIDO')].folioSiguiente").value("0810"))
                .andExpect(jsonPath("$[?(@.tipo=='PEDIDO')].fechaFondo").isNotEmpty());
        mvc.perform(delete(base + "/PEDIDO/fondo").with(csrf()).with(ver)).andExpect(status().isForbidden());
        mvc.perform(delete(base + "/PEDIDO/fondo").with(csrf()).with(editar)).andExpect(status().isNoContent());
    }
}
