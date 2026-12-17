package com.mobilesco.mobilesco_back.modules.productoterminado.infrastructure.in.api.controllers;

import java.security.Principal;
import java.util.List;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import com.mobilesco.mobilesco_back.config.ApiPaths;
import com.mobilesco.mobilesco_back.dto.common.PageResponseDTO;
import com.mobilesco.mobilesco_back.modules.productoterminado.application.usecases.InventarioProductoTerminadoService;
import com.mobilesco.mobilesco_back.modules.productoterminado.infrastructure.in.api.dtos.InventarioProductoTerminadoResponseDTO;
import com.mobilesco.mobilesco_back.modules.productoterminado.infrastructure.in.api.dtos.ProductoTerminadoDTO;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController @RequestMapping(ApiPaths.INVENTARIO_PRODUCTOS_TERMINADOS) @RequiredArgsConstructor
@PreAuthorize("hasAuthority('VIEW_FINISHED_GOODS')")
public class InventarioProductoTerminadoController {
    private final InventarioProductoTerminadoService service;

    /** Producto terminado por dueño: cliente, pedido y orden; o libre. */
    @GetMapping
    public PageResponseDTO<InventarioProductoTerminadoResponseDTO> listar(@RequestParam(required = false) String busqueda,
            @RequestParam(defaultValue = "false") boolean soloLibres,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return service.listar(busqueda, soloLibres, Math.max(0, page), Math.min(100, Math.max(1, size)));
    }

    @GetMapping("/movimientos")
    public List<ProductoTerminadoDTO.Movimiento> movimientos(@RequestParam Long productoId, @RequestParam String color) {
        return service.movimientos(productoId, color);
    }

    @PostMapping("/ajustes")
    @PreAuthorize("hasAuthority('ACTION_FINISHED_GOODS_ADJUST')")
    public void ajustar(@Valid @RequestBody ProductoTerminadoDTO.Ajuste ajuste, Principal principal) {
        service.ajustar(ajuste, principal.getName());
    }
}
