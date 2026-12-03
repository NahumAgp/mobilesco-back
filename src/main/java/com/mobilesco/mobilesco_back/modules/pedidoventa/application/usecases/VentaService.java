package com.mobilesco.mobilesco_back.modules.pedidoventa.application.usecases;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.mobilesco.mobilesco_back.modules.auth.infrastructure.out.persistence.repositories.UsuarioRepository;
import com.mobilesco.mobilesco_back.modules.pedidoventa.domain.models.*;
import com.mobilesco.mobilesco_back.modules.pedidoventa.infrastructure.in.api.dtos.PedidoVentaResponseDTO;
import com.mobilesco.mobilesco_back.modules.pedidoventa.infrastructure.in.api.dtos.VentaDTO.*;
import com.mobilesco.mobilesco_back.modules.pedidoventa.infrastructure.out.persistence.repositories.*;
import com.mobilesco.mobilesco_back.modules.productoterminado.domain.models.MovimientoProductoTerminadoModel;
import com.mobilesco.mobilesco_back.modules.productoterminado.domain.models.TipoMovimientoProductoTerminado;
import com.mobilesco.mobilesco_back.modules.productoterminado.infrastructure.out.persistence.repositories.MovimientoProductoTerminadoRepository;
import com.mobilesco.mobilesco_back.modules.shared.application.exceptions.*;
import lombok.RequiredArgsConstructor;

/** Cierre y cobro de las ventas. Una venta es el pedido que nace al aceptar la cotización. */
@Service @RequiredArgsConstructor
public class VentaService {
    static final ZoneId PLANTA = ZoneId.of("America/Mexico_City");

    private final PedidoVentaRepository pedidoRepository;
    private final PagoVentaRepository pagoRepository;
    private final MovimientoProductoTerminadoRepository movimientoRepository;
    private final UsuarioRepository usuarioRepository;

    /** Agrega quién cerró cada venta y, si se permite, su cobro. */
    @Transactional(readOnly = true)
    public void completar(List<PedidoVentaResponseDTO> ventas, boolean conCobros) {
        if (ventas.isEmpty()) return;
        Map<String, String> nombres = nombres(ventas.stream().flatMap(v -> Stream.of(v.getCreadoPor(), v.getCanceladoPor()).filter(Objects::nonNull)));
        Map<Long, BigDecimal> pagado = conCobros ? pagado(ventas.stream().map(PedidoVentaResponseDTO::getId).toList()) : Map.of();
        ventas.forEach(v -> {
            v.setCerradoPor(nombre(nombres, v.getCreadoPor()));
            v.setCanceladoPor(nombre(nombres, v.getCanceladoPor()));
            if (conCobros) v.setCobro(cobro(v.getTotal(), pagado.getOrDefault(v.getId(), BigDecimal.ZERO),
                    v.getFechaLimitePago(), EstadoPedidoVenta.valueOf(v.getEstado())));
        });
    }

    @Transactional(readOnly = true)
    public List<Entrega> entregas(Long pedidoId) {
        var movimientos = movimientoRepository.findByPedidoVentaIdAndTipoOrderByFechaRegistroDesc(
                pedidoId, TipoMovimientoProductoTerminado.SALIDA_ENTREGA);
        Map<String, String> nombres = nombres(movimientos.stream().map(MovimientoProductoTerminadoModel::getUsuario));
        return movimientos.stream().map(m -> new Entrega(m.getId(), m.getInventario().getProducto().getNombre(),
                m.getCantidad(), nombre(nombres, m.getUsuario()), instante(m.getFechaRegistro()))).toList();
    }

    @Transactional(readOnly = true)
    public Resumen resumen(LocalDate desde, LocalDate hasta) {
        LocalDate hoy = LocalDate.now(PLANTA);
        LocalDate inicio = desde != null ? desde : hasta != null ? LocalDate.of(2000, 1, 1) : hoy.withDayOfMonth(1);
        LocalDate fin = hasta != null ? hasta : hoy;
        var cierres = pedidoRepository.sumarPorVendedor(inicio, fin);
        Map<String, String> nombres = nombres(cierres.stream().map(PedidoVentaRepository.CierresVendedor::getUsuario));
        return new Resumen(inicio, fin,
                cierres.stream().map(PedidoVentaRepository.CierresVendedor::getMonto).reduce(BigDecimal.ZERO, BigDecimal::add),
                pagoRepository.sumarPeriodo(inicio, fin),
                pedidoRepository.sumarVigentes(null).subtract(pagoRepository.sumarVigentes(null)),
                pedidoRepository.sumarVigentes(hoy).subtract(pagoRepository.sumarVigentes(hoy)),
                cierres.stream().map(c -> new Vendedor(nombre(nombres, c.getUsuario()), c.getVentas(), c.getMonto())).toList());
    }

    @Transactional(readOnly = true)
    public Cuenta cuenta(Long pedidoId) {
        return mapear(pedidoRepository.findById(pedidoId).orElseThrow(this::noEncontrada));
    }

    @Transactional
    public Cuenta registrarPago(Long pedidoId, NuevoPago dto, String usuario) {
        PedidoVentaModel pedido = bloquear(pedidoId);
        var anterior = pagoRepository.findBySolicitudId(dto.solicitudId());
        if (anterior.isPresent()) {
            if (!anterior.get().getPedido().getId().equals(pedidoId) || anterior.get().getMonto().compareTo(dto.monto()) != 0)
                throw new ValidationException("Este pago ya se registró con otros datos");
            return mapear(pedido);
        }
        if (pedido.getEstado() == EstadoPedidoVenta.CANCELADO)
            throw new ValidationException("La venta está cancelada y no admite pagos");
        if (dto.fechaPago().isAfter(LocalDate.now(PLANTA)))
            throw new ValidationException("La fecha del pago no puede ser futura");
        BigDecimal saldo = pedido.getTotal().subtract(pagado(List.of(pedidoId)).getOrDefault(pedidoId, BigDecimal.ZERO));
        if (dto.monto().compareTo(saldo) > 0)
            throw new ValidationException("El pago no puede ser mayor al saldo de $" + saldo.setScale(2, RoundingMode.HALF_UP));
        pagoRepository.saveAndFlush(PagoVentaModel.builder().pedido(pedido).solicitudId(dto.solicitudId()).tipo(dto.tipo())
                .fechaPago(dto.fechaPago()).monto(dto.monto()).metodoPago(dto.metodoPago().trim())
                .referencia(limpiar(dto.referencia())).observaciones(limpiar(dto.observaciones()))
                .registradoPor(usuario).build());
        return mapear(pedido);
    }

    @Transactional
    public Cuenta anularPago(Long pedidoId, Long pagoId, String motivo, String usuario) {
        PedidoVentaModel pedido = bloquear(pedidoId);
        PagoVentaModel pago = pagoRepository.findById(pagoId).filter(p -> p.getPedido().getId().equals(pedidoId))
                .orElseThrow(() -> new ResourceNotFoundException("Pago no encontrado"));
        if (pago.getFechaAnulacion() != null) throw new ValidationException("El pago ya estaba anulado");
        pago.setAnuladoPor(usuario);
        pago.setFechaAnulacion(LocalDateTime.now());
        pago.setMotivoAnulacion(motivo.trim());
        pagoRepository.saveAndFlush(pago);
        return mapear(pedido);
    }

    @Transactional
    public Cuenta cambiarFechaLimite(Long pedidoId, LocalDate fecha, String usuario) {
        PedidoVentaModel pedido = bloquear(pedidoId);
        pedido.setFechaLimitePago(fecha);
        pedido.setActualizadoPor(usuario);
        return mapear(pedidoRepository.save(pedido));
    }

    private Cuenta mapear(PedidoVentaModel pedido) {
        var pagos = pagoRepository.findByPedidoIdOrderByFechaRegistroDesc(pedido.getId());
        Map<String, String> nombres = nombres(pagos.stream().flatMap(p -> Stream.of(p.getRegistradoPor(), p.getAnuladoPor()).filter(Objects::nonNull)));
        BigDecimal pagado = pagos.stream().filter(p -> p.getFechaAnulacion() == null)
                .map(PagoVentaModel::getMonto).reduce(BigDecimal.ZERO, BigDecimal::add);
        return new Cuenta(cobro(pedido.getTotal(), pagado, pedido.getFechaLimitePago(), pedido.getEstado()),
                pagos.stream().map(p -> new Pago(p.getId(), p.getTipo(), p.getFechaPago(), p.getMonto(), p.getMetodoPago(),
                        p.getReferencia(), p.getObservaciones(), nombre(nombres, p.getRegistradoPor()), instante(p.getFechaRegistro()),
                        nombre(nombres, p.getAnuladoPor()), instante(p.getFechaAnulacion()), p.getMotivoAnulacion())).toList());
    }

    private Cobro cobro(BigDecimal total, BigDecimal pagado, LocalDate limite, EstadoPedidoVenta estadoVenta) {
        if (estadoVenta == EstadoPedidoVenta.CANCELADO) return new Cobro(pagado, BigDecimal.ZERO, limite, "CANCELADA");
        BigDecimal saldo = total.subtract(pagado);
        String estado = saldo.signum() <= 0 ? "PAGADA"
                : limite != null && limite.isBefore(LocalDate.now(PLANTA)) ? "VENCIDA"
                : pagado.signum() > 0 ? "PARCIAL" : "PENDIENTE";
        return new Cobro(pagado, saldo, limite, estado);
    }

    private Map<Long, BigDecimal> pagado(List<Long> pedidos) {
        return pagoRepository.sumarPorPedido(pedidos).stream()
                .collect(Collectors.toMap(PagoVentaRepository.Cobrado::getPedidoId, PagoVentaRepository.Cobrado::getMonto));
    }

    private Map<String, String> nombres(Stream<String> correos) {
        Set<String> unicos = correos.collect(Collectors.toSet());
        return unicos.isEmpty() ? Map.of() : usuarioRepository.findNombresPorEmail(unicos).stream()
                .collect(Collectors.toMap(UsuarioRepository.NombreUsuario::getEmail, u -> (u.getNombre() + " " + u.getApellido()).trim()));
    }

    private String nombre(Map<String, String> nombres, String correo) {
        return correo == null ? null : nombres.getOrDefault(correo, correo);
    }

    private PedidoVentaModel bloquear(Long id) { return pedidoRepository.findByIdForUpdate(id).orElseThrow(this::noEncontrada); }
    private ResourceNotFoundException noEncontrada() { return new ResourceNotFoundException("Venta no encontrada"); }
    private String limpiar(String texto) { return texto == null || texto.isBlank() ? null : texto.trim(); }

    /** La base guarda la hora del servidor; con el instante, cada pantalla muestra su hora local. */
    static Instant instante(LocalDateTime fecha) { return fecha == null ? null : fecha.atZone(ZoneId.systemDefault()).toInstant(); }
}
