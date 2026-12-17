package com.mobilesco.mobilesco_back.modules.productoterminado.application.usecases;

import java.math.BigDecimal;
import java.text.Normalizer;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.mobilesco.mobilesco_back.dto.common.PageResponseDTO;
import com.mobilesco.mobilesco_back.modules.ordenproduccion.domain.models.*;
import com.mobilesco.mobilesco_back.modules.pedidoventa.domain.models.*;
import com.mobilesco.mobilesco_back.modules.pedidoventa.infrastructure.out.persistence.repositories.PedidoVentaDetalleRepository;
import com.mobilesco.mobilesco_back.modules.producto.domain.models.ProductoModel;
import com.mobilesco.mobilesco_back.modules.producto.infrastructure.out.persistence.repositories.ProductoRepository;
import com.mobilesco.mobilesco_back.modules.productoterminado.domain.models.*;
import com.mobilesco.mobilesco_back.modules.productoterminado.infrastructure.in.api.dtos.InventarioProductoTerminadoResponseDTO;
import com.mobilesco.mobilesco_back.modules.productoterminado.infrastructure.in.api.dtos.ProductoTerminadoDTO;
import com.mobilesco.mobilesco_back.modules.productoterminado.infrastructure.out.persistence.repositories.*;
import com.mobilesco.mobilesco_back.modules.shared.application.exceptions.ResourceNotFoundException;
import com.mobilesco.mobilesco_back.modules.shared.application.exceptions.ValidationException;
import com.mobilesco.mobilesco_back.modules.shared.domain.ColorEstructura;
import lombok.RequiredArgsConstructor;

/**
 * Almacén de producto terminado, separado por producto y color de estructura.
 * Lo apartado para una venta tiene dueño (su pedido y su cliente); el resto queda libre.
 */
@Service @RequiredArgsConstructor
public class InventarioProductoTerminadoService {
    private static final BigDecimal CERO = BigDecimal.ZERO.setScale(3);

    private final InventarioProductoTerminadoRepository inventarioRepository;
    private final MovimientoProductoTerminadoRepository movimientoRepository;
    private final PedidoVentaDetalleRepository pedidoDetalleRepository;
    private final ProductoRepository productoRepository;

    @Transactional(readOnly = true)
    public PageResponseDTO<InventarioProductoTerminadoResponseDTO> listar(String busqueda, boolean soloLibres, int page, int size) {
        List<InventarioProductoTerminadoResponseDTO> filas = new ArrayList<>();
        if (!soloLibres) filas.addAll(filasConDueno());
        filas.addAll(filasLibres());
        String texto = sinAcentos(busqueda);
        if (!texto.isEmpty()) filas.removeIf(f -> !coincide(f, texto));
        filas.sort(Comparator.comparing(InventarioProductoTerminadoResponseDTO::getSku, Comparator.nullsLast(String::compareTo))
                .thenComparing(InventarioProductoTerminadoResponseDTO::getColor)
                .thenComparing(f -> InventarioProductoTerminadoResponseDTO.LIBRE.equals(f.getEstado()))
                .thenComparing(f -> f.getPedidoFolio() == null ? "" : f.getPedidoFolio()));
        int total = filas.size();
        int desde = Math.min(page * size, total);
        List<InventarioProductoTerminadoResponseDTO> contenido = filas.subList(desde, Math.min(desde + size, total));
        return new PageResponseDTO<>(new ArrayList<>(contenido), page, size, total, (total + size - 1) / size);
    }

    @Transactional(readOnly = true)
    public List<ProductoTerminadoDTO.Movimiento> movimientos(Long productoId, String color) {
        return movimientoRepository.findTop50ByInventarioProductoIdAndInventarioColorOrderByFechaRegistroDesc(productoId, color.trim())
                .stream().map(m -> new ProductoTerminadoDTO.Movimiento(m.getId(), m.getTipo().name(), m.getCantidad(),
                        m.getExistenciaAnterior(), m.getExistenciaNueva(),
                        m.getPedidoVenta() == null ? null : m.getPedidoVenta().getFolio(),
                        m.getOrdenProduccion() == null ? null : m.getOrdenProduccion().getFolio(),
                        m.getObservaciones(), m.getUsuario(), m.getFechaRegistro())).toList();
    }

    /** Conteo inicial o corrección: sólo mueve piezas libres; lo apartado para una venta no se toca. */
    @Transactional
    public void ajustar(ProductoTerminadoDTO.Ajuste ajuste, String usuario) {
        ProductoModel producto = productoRepository.findById(ajuste.productoId())
                .orElseThrow(() -> new ResourceNotFoundException("Producto no encontrado"));
        String color = ajuste.color().trim().equalsIgnoreCase(ColorEstructura.SIN_COLOR)
                ? ColorEstructura.SIN_COLOR : ColorEstructura.normalizar(ajuste.color());
        InventarioProductoTerminadoModel inventario = obtenerOCrear(producto, color);
        BigDecimal cantidad = ajuste.cantidad().setScale(3);
        BigDecimal anterior = inventario.getExistencia();
        TipoMovimientoProductoTerminado tipo;
        if (ajuste.tipo() == ProductoTerminadoDTO.TipoAjuste.ENTRADA) {
            if (ColorEstructura.SIN_COLOR.equals(color))
                throw new ValidationException("Indica el color de estructura de las piezas que entran");
            inventario.setExistencia(anterior.add(cantidad));
            tipo = TipoMovimientoProductoTerminado.AJUSTE_ENTRADA;
        } else {
            BigDecimal libre = libre(inventario);
            if (cantidad.compareTo(libre) > 0)
                throw new ValidationException("Sólo hay " + entero(libre) + " piezas libres de " + producto.getSku() + " " + color
                        + "; lo demás está apartado para una venta");
            inventario.setExistencia(anterior.subtract(cantidad));
            tipo = TipoMovimientoProductoTerminado.AJUSTE_SALIDA;
        }
        inventarioRepository.save(inventario);
        movimientoRepository.save(MovimientoProductoTerminadoModel.builder().inventario(inventario).tipo(tipo)
                .cantidad(cantidad).existenciaAnterior(anterior).existenciaNueva(inventario.getExistencia())
                .observaciones(ajuste.motivo().trim()).usuario(usuario).build());
    }

    @Transactional
    public void reservarDisponibles(PedidoVentaModel pedido) {
        for (PedidoVentaDetalleModel detalle : pedido.getDetalles()) {
            InventarioProductoTerminadoModel inventario = obtenerOCrear(detalle);
            BigDecimal pendiente = detalle.getCantidadSolicitada().subtract(detalle.getCantidadEntregada())
                    .subtract(detalle.getCantidadReservada()).max(BigDecimal.ZERO);
            BigDecimal reserva = libre(inventario).min(pendiente);
            if (reserva.signum() > 0) {
                inventario.setReservado(inventario.getReservado().add(reserva));
                detalle.setCantidadReservada(detalle.getCantidadReservada().add(reserva));
                inventarioRepository.save(inventario);
            }
        }
    }

    @Transactional
    public void liberarReservas(PedidoVentaModel pedido) {
        for (PedidoVentaDetalleModel detalle : pedido.getDetalles()) {
            if (detalle.getCantidadReservada().signum() <= 0) continue;
            InventarioProductoTerminadoModel inventario = obtenerOCrear(detalle);
            inventario.setReservado(inventario.getReservado().subtract(detalle.getCantidadReservada()).max(BigDecimal.ZERO));
            detalle.setCantidadReservada(CERO);
            inventarioRepository.save(inventario);
        }
    }

    @Transactional
    public void registrarEntradaProduccion(OrdenProduccionModel orden, OrdenProduccionDetalleModel partida,
            BigDecimal cantidad, Long avanceId, String usuario) {
        if (movimientoRepository.existsByTipoAndReferenciaId(TipoMovimientoProductoTerminado.ENTRADA_PRODUCCION, avanceId)) return;
        PedidoVentaDetalleModel detallePedido = partida.getPedidoVentaDetalle();
        String color = detallePedido != null ? ColorEstructura.normalizar(detallePedido.getColorEstructura())
                : ColorEstructura.normalizar(partida.getColorEstructura());
        InventarioProductoTerminadoModel inventario = obtenerOCrear(partida.getProducto(), color);
        BigDecimal anterior = inventario.getExistencia();
        inventario.setExistencia(anterior.add(cantidad));
        PedidoVentaModel pedido = orden.getPedidoVenta();
        if (detallePedido != null) {
            detallePedido.setCantidadProducida(detallePedido.getCantidadProducida().add(cantidad));
            BigDecimal pendienteReserva = detallePedido.getCantidadSolicitada().subtract(detallePedido.getCantidadEntregada())
                    .subtract(detallePedido.getCantidadReservada()).max(BigDecimal.ZERO);
            BigDecimal reserva = cantidad.min(pendienteReserva);
            detallePedido.setCantidadReservada(detallePedido.getCantidadReservada().add(reserva));
            inventario.setReservado(inventario.getReservado().add(reserva));
            pedidoDetalleRepository.save(detallePedido);
        }
        inventarioRepository.save(inventario);
        movimientoRepository.save(MovimientoProductoTerminadoModel.builder().inventario(inventario)
                .tipo(TipoMovimientoProductoTerminado.ENTRADA_PRODUCCION).cantidad(cantidad)
                .existenciaAnterior(anterior).existenciaNueva(inventario.getExistencia()).ordenProduccion(orden)
                .pedidoVenta(pedido).referenciaId(avanceId).observaciones("Avance de producción " + orden.getFolio())
                .usuario(usuario).build());
    }

    @Transactional
    public void registrarEntrega(PedidoVentaModel pedido, PedidoVentaDetalleModel detalle, BigDecimal cantidad, String usuario) {
        if (cantidad.compareTo(detalle.getCantidadReservada()) > 0)
            throw new ValidationException("Piezas listas de " + detalle.getNombreSnapshot() + ": " + entero(detalle.getCantidadReservada()));
        InventarioProductoTerminadoModel inventario = obtenerOCrear(detalle);
        BigDecimal anterior = inventario.getExistencia();
        if (cantidad.compareTo(anterior) > 0)
            throw new ValidationException("No hay existencia suficiente de " + detalle.getNombreSnapshot() + " " + inventario.getColor());
        inventario.setExistencia(anterior.subtract(cantidad));
        inventario.setReservado(inventario.getReservado().subtract(cantidad).max(BigDecimal.ZERO));
        detalle.setCantidadReservada(detalle.getCantidadReservada().subtract(cantidad));
        detalle.setCantidadEntregada(detalle.getCantidadEntregada().add(cantidad));
        inventarioRepository.save(inventario);
        movimientoRepository.save(MovimientoProductoTerminadoModel.builder().inventario(inventario)
                .tipo(TipoMovimientoProductoTerminado.SALIDA_ENTREGA).cantidad(cantidad)
                .existenciaAnterior(anterior).existenciaNueva(inventario.getExistencia())
                .pedidoVenta(pedido).observaciones("Entrega " + pedido.getFolio()).usuario(usuario).build());
    }

    private List<InventarioProductoTerminadoResponseDTO> filasConDueno() {
        List<PedidoVentaDetalleModel> partidas = inventarioRepository.partidasConDueno();
        if (partidas.isEmpty()) return List.of();
        Map<Long, OrdenProduccionModel> ordenes = inventarioRepository.partidasDeOrden(
                        partidas.stream().map(PedidoVentaDetalleModel::getId).toList()).stream()
                .collect(Collectors.toMap(od -> od.getPedidoVentaDetalle().getId(), OrdenProduccionDetalleModel::getOrden, (a, b) -> b));
        Map<String, LocalDateTime> entradas = new HashMap<>();
        Map<String, Long> inventarioPorClave = new HashMap<>();
        inventarioRepository.findAll().forEach(i -> {
            inventarioPorClave.put(i.getProducto().getId() + "|" + i.getColor(), i.getId());
        });
        for (Object[] fila : movimientoRepository.ultimasEntradasPorPedido())
            entradas.put(fila[0] + "|" + fila[1], (LocalDateTime) fila[2]);
        return partidas.stream().map(d -> {
            PedidoVentaModel pedido = d.getPedido();
            String color = ColorEstructura.normalizar(d.getColorEstructura());
            Long inventarioId = inventarioPorClave.get(d.getProducto().getId() + "|" + color);
            OrdenProduccionModel orden = ordenes.get(d.getId());
            return InventarioProductoTerminadoResponseDTO.builder().productoId(d.getProducto().getId())
                    .sku(d.getSkuSnapshot()).nombre(d.getNombreSnapshot()).color(color).cantidad(d.getCantidadReservada())
                    .estado(InventarioProductoTerminadoResponseDTO.POR_ENTREGAR)
                    .clienteId(pedido.getCliente() == null ? null : pedido.getCliente().getId()).clienteNombre(nombreCliente(pedido))
                    .pedidoId(pedido.getId()).pedidoFolio(pedido.getFolio()).fechaCompromiso(pedido.getFechaCompromiso())
                    .ordenId(orden == null ? null : orden.getId()).ordenFolio(orden == null ? null : orden.getFolio())
                    // Si la venta tomó piezas ya hechas, no hubo entrada para ella: cuenta desde que se cerró la venta.
                    .desde(Optional.ofNullable(inventarioId == null ? null : entradas.get(inventarioId + "|" + pedido.getId()))
                            .orElse(pedido.getFechaRegistro())).build();
        }).toList();
    }

    private List<InventarioProductoTerminadoResponseDTO> filasLibres() {
        Map<Long, LocalDateTime> ultimos = new HashMap<>();
        for (Object[] fila : movimientoRepository.ultimosMovimientos()) ultimos.put((Long) fila[0], (LocalDateTime) fila[1]);
        return inventarioRepository.conLibres().stream().map(i -> InventarioProductoTerminadoResponseDTO.builder()
                .productoId(i.getProducto().getId()).sku(i.getProducto().getSku()).nombre(i.getProducto().getNombre())
                .color(i.getColor()).cantidad(libre(i)).estado(InventarioProductoTerminadoResponseDTO.LIBRE)
                .desde(ultimos.getOrDefault(i.getId(), i.getFechaActualizacion())).build()).toList();
    }

    private static boolean coincide(InventarioProductoTerminadoResponseDTO f, String texto) {
        return Stream.of(f.getSku(), f.getNombre(), f.getColor(), f.getClienteNombre(), f.getPedidoFolio(), f.getOrdenFolio())
                .anyMatch(v -> sinAcentos(v).contains(texto));
    }

    private static String sinAcentos(String s) {
        if (s == null) return "";
        return Normalizer.normalize(s.trim(), Normalizer.Form.NFD).replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT);
    }

    private static BigDecimal libre(InventarioProductoTerminadoModel i) {
        return i.getExistencia().subtract(i.getReservado()).max(BigDecimal.ZERO);
    }

    private static String entero(BigDecimal valor) { return valor.stripTrailingZeros().toPlainString(); }

    private InventarioProductoTerminadoModel obtenerOCrear(PedidoVentaDetalleModel detalle) {
        return obtenerOCrear(detalle.getProducto(), ColorEstructura.normalizar(detalle.getColorEstructura()));
    }

    private InventarioProductoTerminadoModel obtenerOCrear(ProductoModel producto, String color) {
        return inventarioRepository.findForUpdate(producto.getId(), color)
                .orElseGet(() -> inventarioRepository.saveAndFlush(InventarioProductoTerminadoModel.builder()
                        .producto(producto).color(color).existencia(CERO).reservado(CERO).build()));
    }

    private static String nombreCliente(PedidoVentaModel pedido) {
        var c = pedido.getCliente();
        if (c == null) return null;
        if (c.getNombreComercial() != null && !c.getNombreComercial().isBlank()) return c.getNombreComercial();
        if (c.getRazonSocial() != null && !c.getRazonSocial().isBlank()) return c.getRazonSocial();
        return c.getNombre();
    }
}
