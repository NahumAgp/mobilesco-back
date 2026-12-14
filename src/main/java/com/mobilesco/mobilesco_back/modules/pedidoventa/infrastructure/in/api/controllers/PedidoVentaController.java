package com.mobilesco.mobilesco_back.modules.pedidoventa.infrastructure.in.api.controllers;

import java.time.LocalDate;
import java.util.List;
import org.springframework.data.domain.*;
import org.springframework.http.*;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import com.mobilesco.mobilesco_back.config.ApiPaths;
import com.mobilesco.mobilesco_back.dto.common.PageResponseDTO;
import com.mobilesco.mobilesco_back.modules.pedidoventa.application.usecases.FolioHojaVentaService;
import com.mobilesco.mobilesco_back.modules.pedidoventa.application.usecases.PedidoVentaService;
import com.mobilesco.mobilesco_back.modules.pedidoventa.application.usecases.VentaService;
import com.mobilesco.mobilesco_back.modules.pedidoventa.domain.models.*;
import com.mobilesco.mobilesco_back.modules.pedidoventa.infrastructure.in.api.dtos.PedidoVentaResponseDTO;
import com.mobilesco.mobilesco_back.modules.pedidoventa.infrastructure.in.api.dtos.VentaDTO.*;
import com.mobilesco.mobilesco_back.modules.cotizacion.infrastructure.in.api.dtos.CotizacionRequestDTO;
import jakarta.validation.Valid;
import lombok.*;
import lombok.RequiredArgsConstructor;

@RestController @RequestMapping(ApiPaths.PEDIDOS_VENTA) @RequiredArgsConstructor
@PreAuthorize("hasAuthority('VIEW_SALES_ORDERS')")
public class PedidoVentaController {
    private final PedidoVentaService service;
    private final VentaService ventaService;
    private final FolioHojaVentaService folioHojaService;

    @GetMapping
    public PageResponseDTO<PedidoVentaResponseDTO> listar(@RequestParam(required = false) EstadoPedidoVenta estado,
            @RequestParam(required = false) String busqueda, @RequestParam(required = false) LocalDate desde,
            @RequestParam(required = false) LocalDate hasta, @RequestParam(required = false) String cobro,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size, Authentication auth) {
        boolean cobros = puedeVerCobros(auth);
        var ventas = service.listar(estado, busqueda, desde, hasta, cobros ? cobro : null, PageRequest.of(Math.max(0, page), Math.min(100, Math.max(1, size)),
                Sort.by(Sort.Direction.DESC, "fechaRegistro")));
        ventaService.completar(ventas.getContent(), cobros);
        return ventas;
    }

    @GetMapping("/{id}")
    public PedidoVentaResponseDTO obtener(@PathVariable Long id, Authentication auth) { return completar(service.obtener(id), auth); }

    @GetMapping("/{id}/entregas")
    public List<Entrega> entregas(@PathVariable Long id) { return ventaService.entregas(id); }

    @PostMapping("/{id}/entregas")
    @PreAuthorize("hasAuthority('VIEW_SALES_ORDERS') and hasAuthority('ACTION_SALES_DELIVERIES')")
    public PedidoVentaResponseDTO entregar(@PathVariable Long id, @Valid @RequestBody NuevaEntrega entrega, Authentication auth) {
        return completar(service.entregar(id, entrega, auth.getName()), auth);
    }

    /** Hojas membretadas en que se imprimieron el pedido, la orden y los recibos de la venta. */
    @GetMapping("/{id}/folios-hoja")
    public FoliosHoja foliosHoja(@PathVariable Long id) { return folioHojaService.listar(id); }

    @PostMapping("/{id}/folios-hoja")
    public List<FolioHoja> registrarFolioHoja(@PathVariable Long id, @Valid @RequestBody NuevoFolioHoja nuevo, Authentication auth) {
        return folioHojaService.registrar(id, nuevo, auth.getName());
    }

    @PostMapping("/desde-catalogo")
    @PreAuthorize("hasAuthority('VIEW_SALES_ORDERS') and hasAuthority('ACTION_SALES_ORDERS_CREATE') and hasAuthority('VIEW_QUOTES') and hasAuthority('ACTION_QUOTES_CREATE')")
    public ResponseEntity<PedidoVentaResponseDTO> crearDesdeCatalogo(@Valid @RequestBody CotizacionRequestDTO solicitud,
            Authentication auth) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.crearDesdeCatalogo(solicitud, auth.getName()));
    }

    @PostMapping("/desde-cotizacion/{cotizacionId}")
    @PreAuthorize("hasAuthority('VIEW_SALES_ORDERS') and hasAuthority('ACTION_SALES_ORDERS_CREATE') and hasAuthority('VIEW_QUOTES')")
    public ResponseEntity<PedidoVentaResponseDTO> convertir(@PathVariable Long cotizacionId,
            @RequestBody(required = false) ConversionRequest request, Authentication auth) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.convertirCotizacion(cotizacionId,
                request == null ? null : request.getFechaCompromiso(), auth.getName()));
    }

    @PatchMapping("/{id}/confirmar")
    @PreAuthorize("hasAuthority('VIEW_SALES_ORDERS') and hasAuthority('ACTION_SALES_ORDERS_EDIT')")
    public PedidoVentaResponseDTO confirmar(@PathVariable Long id, Authentication auth) { return completar(service.confirmar(id, auth.getName()), auth); }

    @PatchMapping("/{id}/cancelar")
    @PreAuthorize("hasAuthority('VIEW_SALES_ORDERS') and hasAuthority('ACTION_SALES_ORDERS_EDIT')")
    public PedidoVentaResponseDTO cancelar(@PathVariable Long id, Authentication auth) { return completar(service.cancelar(id, auth.getName()), auth); }

    private PedidoVentaResponseDTO completar(PedidoVentaResponseDTO venta, Authentication auth) {
        ventaService.completar(List.of(venta), puedeVerCobros(auth));
        return venta;
    }

    private boolean puedeVerCobros(Authentication auth) {
        return auth.getAuthorities().stream().anyMatch(a -> "VIEW_ACCOUNTS_RECEIVABLE".equals(a.getAuthority()));
    }

    @Data @NoArgsConstructor
    public static class ConversionRequest { private LocalDate fechaCompromiso; }
}
