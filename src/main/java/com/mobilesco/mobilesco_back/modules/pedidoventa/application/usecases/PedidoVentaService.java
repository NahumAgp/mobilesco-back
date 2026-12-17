package com.mobilesco.mobilesco_back.modules.pedidoventa.application.usecases;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import org.springframework.data.domain.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.mobilesco.mobilesco_back.dto.common.PageResponseDTO;
import com.mobilesco.mobilesco_back.modules.cotizacion.domain.models.*;
import com.mobilesco.mobilesco_back.modules.cotizacion.application.usecases.CotizacionService;
import com.mobilesco.mobilesco_back.modules.cotizacion.infrastructure.in.api.dtos.CotizacionRequestDTO;
import com.mobilesco.mobilesco_back.modules.cotizacion.infrastructure.in.api.dtos.CotizacionResponseDTO;
import com.mobilesco.mobilesco_back.modules.cotizacion.infrastructure.out.persistence.repositories.CotizacionRepository;
import com.mobilesco.mobilesco_back.modules.pedidoventa.domain.models.*;
import com.mobilesco.mobilesco_back.modules.pedidoventa.infrastructure.in.api.dtos.PedidoVentaResponseDTO;
import com.mobilesco.mobilesco_back.modules.pedidoventa.infrastructure.in.api.dtos.VentaDTO.NuevaEntrega;
import com.mobilesco.mobilesco_back.modules.pedidoventa.infrastructure.out.persistence.repositories.PedidoVentaRepository;
import com.mobilesco.mobilesco_back.modules.productoterminado.application.usecases.InventarioProductoTerminadoService;
import com.mobilesco.mobilesco_back.modules.ordenproduccion.application.usecases.OrdenProduccionService;
import com.mobilesco.mobilesco_back.modules.ordenproduccion.infrastructure.in.api.dtos.OrdenProduccionAccionesDTO.Conversion;
import com.mobilesco.mobilesco_back.modules.shared.application.exceptions.*;
import com.mobilesco.mobilesco_back.modules.shared.domain.ColorEstructura;
import lombok.RequiredArgsConstructor;

@Service @RequiredArgsConstructor
public class PedidoVentaService {
    private final PedidoVentaRepository pedidoRepository;
    private final CotizacionRepository cotizacionRepository;
    private final InventarioProductoTerminadoService inventarioService;
    private final AlertaFaltanteInsumosPedidoService alertaFaltantesService;
    private final CotizacionService cotizacionService;
    private final OrdenProduccionService ordenProduccionService;

    @Transactional
    public PedidoVentaResponseDTO crearDesdeCatalogo(CotizacionRequestDTO solicitud, String usuario) {
        if (solicitud.getClienteId() == null)
            throw new ValidationException("Selecciona un cliente para generar el pedido de venta");
        solicitud.setEstado(EstadoCotizacion.PENDIENTE);
        Long cotizacionId = cotizacionService.crear(solicitud).getId();
        cotizacionService.cambiarEstado(cotizacionId, EstadoCotizacion.ACEPTADA);
        return convertirCotizacion(cotizacionId, null, usuario);
    }

    /** Al aceptar una cotización se crean, en la misma operación, su pedido y la orden de producción que haga falta. */
    @Transactional
    public CotizacionResponseDTO cambiarEstadoCotizacion(Long cotizacionId, EstadoCotizacion estado, String usuario) {
        CotizacionResponseDTO cotizacion = cotizacionService.cambiarEstado(cotizacionId, estado);
        if (estado != EstadoCotizacion.ACEPTADA) return cotizacion;
        if (cotizacion.getClienteId() == null)
            throw new ValidationException("Edita la cotización y asígnale un cliente antes de aceptarla");
        convertirCotizacion(cotizacionId, null, usuario);
        return cotizacionService.obtener(cotizacionId);
    }

    @Transactional(readOnly = true)
    public PageResponseDTO<PedidoVentaResponseDTO> listar(EstadoPedidoVenta estado, String busqueda,
            LocalDate desde, LocalDate hasta, String cobro, Pageable pageable) {
        String texto = busqueda == null || busqueda.isBlank() ? null : busqueda.trim();
        Page<PedidoVentaResponseDTO> page = pedidoRepository.buscar(estado, texto, desde, hasta, cobro,
                LocalDate.now(VentaService.PLANTA), pageable).map(this::mapear);
        return new PageResponseDTO<>(page.getContent(), page.getNumber(), page.getSize(), page.getTotalElements(), page.getTotalPages());
    }

    @Transactional(readOnly = true)
    public PedidoVentaResponseDTO obtener(Long id) { return mapear(buscar(id)); }

    @Transactional
    public PedidoVentaResponseDTO convertirCotizacion(Long cotizacionId, LocalDate fechaCompromiso, String usuario) {
        CotizacionModel cotizacion = cotizacionRepository.findByIdForUpdate(cotizacionId)
                .orElseThrow(() -> new ResourceNotFoundException("Cotización no encontrada"));
        if (cotizacion.getEstado() != EstadoCotizacion.ACEPTADA)
            throw new ValidationException("Sólo una cotización aceptada puede convertirse en pedido de venta");
        if (pedidoRepository.existsByCotizacionId(cotizacionId))
            throw new ValidationException("La cotización ya tiene un pedido de venta");
        if (cotizacion.getCliente() == null)
            throw new ValidationException("La cotización debe tener un cliente antes de convertirse en pedido");

        LocalDate hoy = LocalDate.now(VentaService.PLANTA);
        Integer diasCredito = cotizacion.getCliente().getDiasCredito();
        PedidoVentaModel pedido = PedidoVentaModel.builder()
                .fechaLimitePago(diasCredito != null && diasCredito > 0 ? hoy.plusDays(diasCredito) : null)
                .folio("TMP-" + java.util.UUID.randomUUID().toString().replace("-", "").substring(0, 12))
                .cotizacion(cotizacion).cliente(cotizacion.getCliente()).estado(EstadoPedidoVenta.BORRADOR)
                .fechaPedido(hoy).fechaCompromiso(fechaCompromiso).total(cotizacion.getTotal())
                .notas(cotizacion.getNotas()).creadoPor(usuario).actualizadoPor(usuario).build();
        for (CotizacionDetalleModel item : cotizacion.getDetalles()) {
            pedido.agregarDetalle(PedidoVentaDetalleModel.builder()
                    .producto(item.getProducto()).skuSnapshot(item.getSkuSnapshot()).nombreSnapshot(item.getNombreSnapshot())
                    .colorEstructura(ColorEstructura.normalizar(item.getColorEstructura()))
                    .cantidadSolicitada(BigDecimal.valueOf(item.getCantidad()).setScale(3))
                    .cantidadProducida(BigDecimal.ZERO.setScale(3)).cantidadReservada(BigDecimal.ZERO.setScale(3))
                    .cantidadEntregada(BigDecimal.ZERO.setScale(3)).precioUnitario(item.getPrecioUnitario())
                    .importe(item.getImporte()).build());
        }
        pedidoRepository.saveAndFlush(pedido);
        pedido.setFolio("PV-" + hoy.getYear() + "-" + String.format("%05d", pedido.getId()));
        cotizacion.setEstado(EstadoCotizacion.COMPLETADA);
        cotizacionRepository.save(cotizacion);
        return confirmar(pedido, usuario);
    }

    @Transactional
    public PedidoVentaResponseDTO confirmar(Long id, String usuario) {
        PedidoVentaModel pedido = buscar(id);
        if (pedido.getEstado() != EstadoPedidoVenta.BORRADOR)
            throw new ValidationException("Sólo un pedido en borrador puede confirmarse");
        return confirmar(pedido, usuario);
    }

    private PedidoVentaResponseDTO confirmar(PedidoVentaModel pedido, String usuario) {
        pedido.setEstado(EstadoPedidoVenta.CONFIRMADO);
        pedido.setActualizadoPor(usuario);
        inventarioService.reservarDisponibles(pedido);
        actualizarEstadoListo(pedido);
        pedidoRepository.save(pedido);
        alertaFaltantesService.notificarFaltantes(pedido.getId());
        if (pedido.getEstado() == EstadoPedidoVenta.CONFIRMADO)
            ordenProduccionService.crearDesdePedido(pedido.getId(), new Conversion(), usuario);
        return mapear(pedido);
    }

    @Transactional
    public PedidoVentaResponseDTO cancelar(Long id, String usuario) {
        PedidoVentaModel pedido = bloquear(id);
        if (pedido.getEstado() == EstadoPedidoVenta.CANCELADO || pedido.getEstado() == EstadoPedidoVenta.ENTREGADO)
            throw new ValidationException("El pedido ya no admite cancelación");
        if (pedido.getDetalles().stream().anyMatch(d -> d.getCantidadEntregada().signum() > 0))
            throw new ValidationException("No se puede cancelar un pedido con entregas registradas");
        ordenProduccionService.cancelarActivaDePedido(id, usuario);
        inventarioService.liberarReservas(pedido);
        pedido.setEstado(EstadoPedidoVenta.CANCELADO);
        pedido.setCanceladoPor(usuario);
        pedido.setFechaCancelacion(LocalDateTime.now());
        pedido.setActualizadoPor(usuario);
        return mapear(pedidoRepository.save(pedido));
    }

    /** Entrega piezas ya reservadas para la venta y las descuenta de la existencia. */
    @Transactional
    public PedidoVentaResponseDTO entregar(Long id, NuevaEntrega entrega, String usuario) {
        PedidoVentaModel pedido = bloquear(id);
        if (pedido.getEstado() == EstadoPedidoVenta.BORRADOR || pedido.getEstado() == EstadoPedidoVenta.CANCELADO
                || pedido.getEstado() == EstadoPedidoVenta.ENTREGADO)
            throw new ValidationException("La venta no admite entregas");
        for (var partida : entrega.partidas()) {
            PedidoVentaDetalleModel detalle = pedido.getDetalles().stream().filter(d -> d.getId().equals(partida.detalleId()))
                    .findFirst().orElseThrow(() -> new ValidationException("El producto no pertenece a esta venta"));
            inventarioService.registrarEntrega(pedido, detalle, partida.cantidad(), usuario);
        }
        pedido.setEstado(pedido.getDetalles().stream().allMatch(d -> d.getCantidadEntregada().compareTo(d.getCantidadSolicitada()) >= 0)
                ? EstadoPedidoVenta.ENTREGADO : EstadoPedidoVenta.PARCIALMENTE_ENTREGADO);
        pedido.setActualizadoPor(usuario);
        return mapear(pedidoRepository.save(pedido));
    }

    public void actualizarEstadoListo(PedidoVentaModel pedido) {
        boolean completo = pedido.getDetalles().stream()
                .allMatch(d -> d.getCantidadReservada().add(d.getCantidadEntregada()).compareTo(d.getCantidadSolicitada()) >= 0);
        if (completo && pedido.getEstado() != EstadoPedidoVenta.CANCELADO && pedido.getEstado() != EstadoPedidoVenta.ENTREGADO)
            pedido.setEstado(EstadoPedidoVenta.LISTO);
    }

    private PedidoVentaModel bloquear(Long id) {
        return pedidoRepository.findByIdForUpdate(id).orElseThrow(() -> new ResourceNotFoundException("Pedido de venta no encontrado"));
    }

    private PedidoVentaModel buscar(Long id) {
        return pedidoRepository.findById(id).orElseThrow(() -> new ResourceNotFoundException("Pedido de venta no encontrado"));
    }

    private String nombreCliente(PedidoVentaModel pedido) {
        var c = pedido.getCliente();
        if (c == null) return null;
        if (c.getNombreComercial() != null && !c.getNombreComercial().isBlank()) return c.getNombreComercial();
        if (c.getRazonSocial() != null && !c.getRazonSocial().isBlank()) return c.getRazonSocial();
        return c.getNombre();
    }

    private PedidoVentaResponseDTO mapear(PedidoVentaModel pedido) {
        var produccion=ordenProduccionService.resumenPedido(pedido.getId());
        var detalles = pedido.getDetalles().stream().map(d -> PedidoVentaResponseDTO.Detalle.builder()
                .id(d.getId()).productoId(d.getProducto().getId()).sku(d.getSkuSnapshot()).nombre(d.getNombreSnapshot()).colorEstructura(d.getColorEstructura())
                .cantidadSolicitada(d.getCantidadSolicitada()).cantidadProducida(d.getCantidadProducida())
                .cantidadReservada(d.getCantidadReservada()).cantidadEntregada(d.getCantidadEntregada())
                .pendienteProduccion(d.getCantidadSolicitada().subtract(d.getCantidadReservada()).subtract(d.getCantidadEntregada()).max(BigDecimal.ZERO))
                .precioUnitario(d.getPrecioUnitario()).importe(d.getImporte()).build()).toList();
        return PedidoVentaResponseDTO.builder().id(pedido.getId()).folio(pedido.getFolio()).estado(pedido.getEstado().name())
                .ordenProduccionId(produccion==null?null:produccion.ordenId())
                .porcentajeFabricacion(produccion==null?null:produccion.porcentajeFabricacion())
                .cotizacionId(pedido.getCotizacion() == null ? null : pedido.getCotizacion().getId())
                .cotizacionFolio(pedido.getCotizacion() == null ? null : pedido.getCotizacion().getFolio())
                .clienteId(pedido.getCliente() == null ? null : pedido.getCliente().getId()).clienteNombre(nombreCliente(pedido))
                .fechaPedido(pedido.getFechaPedido()).fechaCompromiso(pedido.getFechaCompromiso()).total(pedido.getTotal())
                .notas(pedido.getNotas()).creadoPor(pedido.getCreadoPor()).actualizadoPor(pedido.getActualizadoPor())
                .fechaLimitePago(pedido.getFechaLimitePago()).fechaCierre(VentaService.instante(pedido.getFechaRegistro()))
                .canceladoPor(pedido.getCanceladoPor()).fechaCancelacion(VentaService.instante(pedido.getFechaCancelacion()))
                .fechaRegistro(pedido.getFechaRegistro()).fechaActualizacion(pedido.getFechaActualizacion()).detalles(detalles).build();
    }
}
