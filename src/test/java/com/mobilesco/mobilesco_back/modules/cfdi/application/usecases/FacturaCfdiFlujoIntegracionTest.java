package com.mobilesco.mobilesco_back.modules.cfdi.application.usecases;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import com.mobilesco.mobilesco_back.modules.cfdi.CfdiXmlFixtures;
import com.mobilesco.mobilesco_back.modules.cfdi.CfdiXmlFixtures.Linea;
import com.mobilesco.mobilesco_back.modules.cfdi.domain.models.EstadosCfdi;
import com.mobilesco.mobilesco_back.modules.cfdi.infrastructure.in.api.dtos.CfdiDtos;
import com.mobilesco.mobilesco_back.modules.cfdi.infrastructure.out.persistence.repositories.FacturaCfdiRepository;
import com.mobilesco.mobilesco_back.modules.compra.application.usecases.DetalleCompraService;
import com.mobilesco.mobilesco_back.modules.compra.domain.models.CompraModel;
import com.mobilesco.mobilesco_back.modules.compra.domain.models.DetalleCompraModel;
import com.mobilesco.mobilesco_back.modules.compra.infrastructure.out.persistence.repositories.CompraRepository;
import com.mobilesco.mobilesco_back.modules.compra.infrastructure.out.persistence.repositories.DetalleCompraRepository;
import com.mobilesco.mobilesco_back.modules.configuracion.infrastructure.out.persistence.repositories.ConfiguracionSistemaRepository;
import com.mobilesco.mobilesco_back.modules.insumo.domain.models.InsumoModel;
import com.mobilesco.mobilesco_back.modules.insumo.infrastructure.out.persistence.repositories.InsumoRepository;
import com.mobilesco.mobilesco_back.modules.proveedor.domain.models.ProveedorModel;
import com.mobilesco.mobilesco_back.modules.proveedor.infrastructure.out.persistence.repositories.ProveedorRepository;
import com.mobilesco.mobilesco_back.modules.shared.application.exceptions.ValidationException;
import com.mobilesco.mobilesco_back.modules.unidadmedida.domain.models.UnidadMedidaModel;
import com.mobilesco.mobilesco_back.modules.unidadmedida.infrastructure.out.persistence.repositories.UnidadMedidaRepository;

/**
 * Flujo completo contra H2 con migraciones reales: importar → conciliar → compra → recepción.
 * Usa una base propia para que los datos confirmados no afecten otras pruebas.
 */
@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:mobilesco_cfdi;MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE;LOCK_TIMEOUT=15000")
@ActiveProfiles("test")
class FacturaCfdiFlujoIntegracionTest {

    @Autowired private FacturaCfdiImportacionService importacion;
    @Autowired private FacturaCfdiService facturas;
    @Autowired private DetalleCompraService detalleCompraService;
    @Autowired private FacturaCfdiRepository facturaRepository;
    @Autowired private CompraRepository compraRepository;
    @Autowired private DetalleCompraRepository detalleCompraRepository;
    @Autowired private ProveedorRepository proveedorRepository;
    @Autowired private InsumoRepository insumoRepository;
    @Autowired private UnidadMedidaRepository unidadRepository;
    @Autowired private ConfiguracionSistemaRepository configuracionRepository;

    private final Random random = new Random();
    private String sufijo;
    private String receptorRfc;
    private ProveedorModel proveedor;
    private UnidadMedidaModel pieza;
    private UnidadMedidaModel caja;
    private UnidadMedidaModel metro;
    private InsumoModel tornillo;
    private InsumoModel tela;

    @BeforeEach
    void preparar() {
        sufijo = Integer.toString(random.nextInt(1_000_000), 36).toUpperCase(Locale.ROOT);
        receptorRfc = configuracionRepository.findAll().stream()
                .map(c -> c.getRfc()).filter(r -> r != null && !r.isBlank()).findFirst()
                .map(r -> r.trim().toUpperCase(Locale.ROOT)).orElse("MOB010101XY2");
        ProveedorModel nuevo = new ProveedorModel();
        nuevo.setRazonSocial("Proveedor CFDI " + sufijo);
        nuevo.setRfc(rfcAleatorio());
        nuevo.setActivo(true);
        proveedor = proveedorRepository.save(nuevo);
        pieza = unidad("Pieza", "pz");
        caja = unidad("Caja", "cj");
        metro = unidad("Metro", "m");
        tornillo = insumo("TOR", "Tornillo galvanizado " + sufijo, pieza);
        tela = insumo("TEL", "Tela pana azul " + sufijo, metro);
    }

    @Test
    void flujoCompletoSinOrdenConEquivalenciasConversionYRecepcionParcial() {
        // Primera factura: nada conocido todavía.
        String uuid = uuid();
        byte[] xml = CfdiXmlFixtures.cfdi(uuid, proveedor.getRfc(), receptorRfc, List.of(
                new Linea("TOR-8", "Tornillo galvanizado " + sufijo, "5", "XBX", "250"),
                new Linea("TL-1", "Tela pana azul " + sufijo, "12.5", "MTR", "80"),
                new Linea(null, "Servicio de flete", "1", "E48", "300")));
        var resultado = importacion.importar(xml, "factura.xml");
        assertTrue(resultado.exito());
        assertEquals(EstadosCfdi.FACTURA_PENDIENTE_CONCILIACION, resultado.estado());
        Long facturaId = resultado.facturaId();

        var detalle = facturas.obtener(facturaId);
        var lTornillo = detalle.conceptos().get(0);
        var lTela = detalle.conceptos().get(1);
        var lFlete = detalle.conceptos().get(2);
        assertEquals(EstadosCfdi.CONCEPTO_SUGERIDO, lTornillo.estadoConciliacion());
        assertEquals(tornillo.getId(), lTornillo.insumoId());
        assertEquals(EstadosCfdi.CONCEPTO_PENDIENTE, lFlete.estadoConciliacion());

        // El XML no toca inventario.
        assertEquals(0.0, stock(tornillo));

        // Revisión humana: 1 caja = 100 piezas; tela por metro; flete no inventariable.
        facturas.conciliarConcepto(facturaId, lTornillo.id(),
                new CfdiDtos.ConciliarConceptoRequest("CONFIRMAR", tornillo.getId(), caja.getId(), new BigDecimal("100"), true));
        facturas.conciliarConcepto(facturaId, lTela.id(),
                new CfdiDtos.ConciliarConceptoRequest("CONFIRMAR", tela.getId(), metro.getId(), BigDecimal.ONE, true));
        assertThrows(ValidationException.class, () -> facturas.generarCompra(facturaId,
                new CfdiDtos.GenerarCompraRequest("EFECTIVO", null)), "no debe generar con líneas pendientes");
        facturas.conciliarConcepto(facturaId, lFlete.id(),
                new CfdiDtos.ConciliarConceptoRequest("IGNORAR", null, null, null, null));
        assertEquals(EstadosCfdi.FACTURA_CONCILIADA, facturas.obtener(facturaId).resumen().estado());

        var compra = facturas.generarCompra(facturaId, new CfdiDtos.GenerarCompraRequest("EFECTIVO", null));
        assertEquals("PENDIENTE", compra.compra().estado());
        assertEquals(2, compra.partidas());
        assertEquals(0.0, stock(tornillo), "generar la compra tampoco mueve inventario");

        // Reintento: misma compra, sin duplicar.
        var reintento = facturas.generarCompra(facturaId, new CfdiDtos.GenerarCompraRequest("EFECTIVO", null));
        assertEquals(compra.compra().id(), reintento.compra().id());
        assertEquals(1, compraRepository.findByProveedorIdAndActivoTrue(proveedor.getId()).size());

        // Cinco cajas de 100 → 500 piezas; se reciben sólo 4 cajas (recepción parcial).
        var detalleTornillo = detalleCompraRepository.findByCompraId(compra.compra().id()).stream()
                .filter(d -> d.getInsumo().getId().equals(tornillo.getId())).findFirst().orElseThrow();
        assertEquals(5.0, detalleTornillo.getCantidad());
        assertEquals(100.0, detalleTornillo.getFactorConversion());
        assertEquals(250.0, detalleTornillo.getPrecioUnitario());
        String recepcionId = UUID.randomUUID().toString();
        detalleCompraService.recibirParcial(detalleTornillo.getId(), 4.0, "Chofer", "Faltó una caja", "almacen", recepcionId);
        assertEquals(400.0, stock(tornillo));
        // El mismo identificador de recepción no vuelve a sumar (reintento de red).
        detalleCompraService.recibirParcial(detalleTornillo.getId(), 4.0, "Chofer", "Faltó una caja", "almacen", recepcionId);
        assertEquals(400.0, stock(tornillo));
        assertEquals("RECIBIDA_PARCIAL", compraRepository.findById(compra.compra().id()).orElseThrow().getEstado());

        // Reimportar el mismo archivo no duplica nada.
        var duplicada = importacion.importar(xml, "copia.xml");
        assertTrue(duplicada.duplicada());
        assertEquals(facturaId, duplicada.facturaId());

        // Segunda factura del proveedor: las equivalencias aprobadas se aplican solas.
        var segunda = importacion.importar(CfdiXmlFixtures.cfdi(uuid(), proveedor.getRfc(), receptorRfc, List.of(
                new Linea("TOR-8", "Tornillo galv. caja", "2", "XBX", "250"),
                new Linea("TL-1", "Tela", "3", "MTR", "80"))), "segunda.xml");
        assertEquals(EstadosCfdi.FACTURA_CONCILIADA, segunda.estado());
        var conceptos = facturas.obtener(segunda.facturaId()).conceptos();
        assertEquals(EstadosCfdi.ORIGEN_EQUIVALENCIA, conceptos.get(0).origenSugerencia());
        assertEquals(0, new BigDecimal("200").compareTo(conceptos.get(0).cantidadUnidadConsumo()));
    }

    @Test
    void compraConOrdenPreviaSeVinculaYReportaDiferencias() {
        CompraModel orden = compraRepository.save(CompraModel.builder()
                .folio("OC-" + sufijo).fechaCompra(LocalDate.now()).proveedor(proveedor)
                .subtotal(30.0).impuesto(0.0).total(30.0).estado("PENDIENTE").activo(true).build());
        detalleCompraRepository.save(DetalleCompraModel.builder()
                .compra(orden).insumo(tornillo).unidadCompra(pieza).cantidad(10.0).factorConversion(1.0)
                .precioUnitario(3.0).cantidadRecibida(0.0).subtotal(30.0).build());

        Long facturaId = importacion.importar(CfdiXmlFixtures.cfdi(uuid(), proveedor.getRfc(), receptorRfc, List.of(
                new Linea("X-1", "Tornillo galv " + sufijo, "8", "H87", "3"))), "oc.xml").facturaId();
        var detalle = facturas.sugerir(facturaId, orden.getId());
        var linea = detalle.conceptos().get(0);
        assertEquals(EstadosCfdi.ORIGEN_ORDEN_COMPRA, linea.origenSugerencia());
        assertTrue(detalle.ordenesAbiertas().stream().anyMatch(o -> o.id().equals(orden.getId())));

        facturas.conciliarConcepto(facturaId, linea.id(), new CfdiDtos.ConciliarConceptoRequest(
                "CONFIRMAR", linea.insumoId(), linea.unidadCompraId(), linea.factorConversion(), true));
        var vinculo = facturas.vincularCompra(facturaId, orden.getId());

        assertEquals(1, vinculo.diferencias().size(), "factura de 8 contra orden de 10");
        assertEquals(EstadosCfdi.FACTURA_VINCULADA_ORDEN, facturas.obtener(facturaId).resumen().estado());
        assertEquals(0.0, stock(tornillo));
        assertEquals(orden.getId(), facturas.vincularCompra(facturaId, orden.getId()).compra().id(), "idempotente");
    }

    @Test
    void nuevoCodigoDelProveedorGeneraNuevaEquivalenciaValidada() {
        Long primera = importacion.importar(CfdiXmlFixtures.cfdi(uuid(), proveedor.getRfc(), receptorRfc, List.of(
                new Linea("TOR-8", "Tornillo galvanizado " + sufijo, "1", "H87", "3"))), "a.xml").facturaId();
        var linea = facturas.obtener(primera).conceptos().get(0);
        facturas.conciliarConcepto(primera, linea.id(),
                new CfdiDtos.ConciliarConceptoRequest("CONFIRMAR", tornillo.getId(), pieza.getId(), BigDecimal.ONE, true));

        // El proveedor cambió su código: no se reconoce automáticamente, sólo se sugiere.
        Long segunda = importacion.importar(CfdiXmlFixtures.cfdi(uuid(), proveedor.getRfc(), receptorRfc, List.of(
                new Linea("TOR-8-NEW", "Tornillo galvanizado " + sufijo, "1", "H87", "3"))), "b.xml").facturaId();
        var sugerido = facturas.obtener(segunda).conceptos().get(0);
        assertEquals(EstadosCfdi.CONCEPTO_SUGERIDO, sugerido.estadoConciliacion());
        var confirmado = facturas.conciliarConcepto(segunda, sugerido.id(),
                new CfdiDtos.ConciliarConceptoRequest("CONFIRMAR", tornillo.getId(), pieza.getId(), BigDecimal.ONE, true));
        assertNotNull(confirmado.equivalenciaId());
        assertFalse(confirmado.equivalenciaId().equals(facturas.obtener(primera).conceptos().get(0).equivalenciaId()));
    }

    @Test
    void productoDesconocidoQuedaParaRevisionYNoSeCreaInsumo() {
        long insumosAntes = insumoRepository.count();
        var resultado = importacion.importar(CfdiXmlFixtures.cfdi(uuid(), proveedor.getRfc(), receptorRfc, List.of(
                new Linea("ZZZ-1", "Componente desconocido xyzq", "1", "H87", "10"))), "x.xml");
        assertEquals(EstadosCfdi.CONCEPTO_PENDIENTE, facturas.obtener(resultado.facturaId()).conceptos().get(0).estadoConciliacion());
        assertEquals(insumosAntes, insumoRepository.count());
    }

    @Test
    void proveedorDesconocidoNoSeCreaAutomaticamente() {
        long antes = proveedorRepository.count();
        var resultado = importacion.importar(CfdiXmlFixtures.cfdi(uuid(), rfcAleatorio(), receptorRfc, List.of(
                new Linea("A", "Algo", "1", "H87", "10"))), "p.xml");
        assertEquals(EstadosCfdi.FACTURA_PENDIENTE_PROVEEDOR, resultado.estado());
        assertEquals(antes, proveedorRepository.count());
        assertFalse(resultado.advertencias().isEmpty());
    }

    @Test
    void cfdiCanceladoBloqueaConciliacionYCompra() {
        Long facturaId = importacion.importar(CfdiXmlFixtures.cfdi(uuid(), proveedor.getRfc(), receptorRfc, List.of(
                new Linea("TOR-8", "Tornillo galvanizado " + sufijo, "1", "H87", "3"))), "c.xml").facturaId();
        facturas.registrarEstadoSat(facturaId, new CfdiDtos.EstadoSatRequest("CANCELADO", "Consulta SAT"));
        var linea = facturas.obtener(facturaId).conceptos().get(0);
        assertThrows(ValidationException.class, () -> facturas.conciliarConcepto(facturaId, linea.id(),
                new CfdiDtos.ConciliarConceptoRequest("CONFIRMAR", tornillo.getId(), pieza.getId(), BigDecimal.ONE, false)));
        assertThrows(ValidationException.class, () -> facturas.generarCompra(facturaId,
                new CfdiDtos.GenerarCompraRequest("EFECTIVO", null)));
    }

    @Test
    void comprobanteQueNoEsIngresoSeRechaza() {
        byte[] pago = CfdiXmlFixtures.cfdi("4.0", "P", uuid(), proveedor.getRfc(), receptorRfc,
                List.of(new Linea(null, "Pago", "1", "ACT", "0")), true);
        assertThrows(ValidationException.class, () -> importacion.importar(pago, "pago.xml"));
    }

    @Test
    void dosUsuariosGenerandoLaCompraALaVezSoloCreanUna() throws Exception {
        Long facturaId = importacion.importar(CfdiXmlFixtures.cfdi(uuid(), proveedor.getRfc(), receptorRfc, List.of(
                new Linea("TOR-8", "Tornillo galvanizado " + sufijo, "3", "H87", "3"))), "d.xml").facturaId();
        var linea = facturas.obtener(facturaId).conceptos().get(0);
        facturas.conciliarConcepto(facturaId, linea.id(),
                new CfdiDtos.ConciliarConceptoRequest("CONFIRMAR", tornillo.getId(), pieza.getId(), BigDecimal.ONE, false));

        ExecutorService executor = Executors.newFixedThreadPool(2);
        CountDownLatch salida = new CountDownLatch(1);
        try {
            List<Future<CfdiDtos.ResultadoCompra>> futuros = new ArrayList<>();
            for (int i = 0; i < 2; i++) {
                futuros.add(executor.submit(() -> {
                    salida.await();
                    return facturas.generarCompra(facturaId, new CfdiDtos.GenerarCompraRequest("EFECTIVO", null));
                }));
            }
            salida.countDown();
            Long a = futuros.get(0).get(30, TimeUnit.SECONDS).compra().id();
            Long b = futuros.get(1).get(30, TimeUnit.SECONDS).compra().id();
            assertEquals(a, b);
        } finally {
            executor.shutdownNow();
        }
        assertEquals(1, compraRepository.findByProveedorIdAndActivoTrue(proveedor.getId()).size());
        assertEquals(1, facturaRepository.findByCompraId(
                compraRepository.findByProveedorIdAndActivoTrue(proveedor.getId()).get(0).getId()).size());
    }

    private double stock(InsumoModel insumo) {
        return insumoRepository.findById(insumo.getId()).orElseThrow().getStockActual();
    }

    private UnidadMedidaModel unidad(String nombre, String simbolo) {
        UnidadMedidaModel unidad = new UnidadMedidaModel();
        unidad.setNombre(nombre + " " + sufijo);
        unidad.setSimbolo(simbolo);
        unidad.setTipo("CONTEO");
        unidad.setEstado(true);
        return unidadRepository.save(unidad);
    }

    private InsumoModel insumo(String prefijo, String nombre, UnidadMedidaModel unidad) {
        return insumoRepository.save(InsumoModel.builder()
                .codigo(prefijo + "-" + sufijo)
                .nombre(nombre)
                .unidadMedida(unidad)
                .stockActual(0.0)
                .stockApartado(0.0)
                .activo(true)
                .build());
    }

    private String rfcAleatorio() {
        String letras = "ABCDEFGHIJKLMNOPQRSTUVWXYZ";
        StringBuilder rfc = new StringBuilder();
        for (int i = 0; i < 3; i++) rfc.append(letras.charAt(random.nextInt(letras.length())));
        rfc.append("010101");
        for (int i = 0; i < 3; i++) rfc.append(letras.charAt(random.nextInt(letras.length())));
        return rfc.toString();
    }

    private static String uuid() {
        return UUID.randomUUID().toString().toUpperCase(Locale.ROOT);
    }
}
