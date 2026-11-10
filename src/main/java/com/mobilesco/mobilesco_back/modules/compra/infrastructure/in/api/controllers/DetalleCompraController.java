package com.mobilesco.mobilesco_back.modules.compra.infrastructure.in.api.controllers;

import com.mobilesco.mobilesco_back.config.ApiPaths;
import com.mobilesco.mobilesco_back.modules.compra.infrastructure.in.api.dtos.DetalleCompraCreateDTO;
import com.mobilesco.mobilesco_back.modules.compra.infrastructure.in.api.dtos.DetalleCompraResponseDTO;
import com.mobilesco.mobilesco_back.modules.compra.infrastructure.in.api.dtos.DetalleCompraUpdateDTO;
import com.mobilesco.mobilesco_back.modules.compra.application.usecases.DetalleCompraService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@Tag(name = "Detalles de Compra", description = "Gestión de detalles de compras de insumos")
@RestController
@RequestMapping(ApiPaths.DETALLES_COMPRA)
@RequiredArgsConstructor
public class DetalleCompraController {

    private static final String PERMISO_VER_COMPRAS = "hasAuthority('VIEW_PURCHASES')";
    private static final String ROLES_GESTION_COMPRAS = "hasAuthority('VIEW_PURCHASES') and hasAuthority('ACTION_PURCHASES_EDIT')";

    private final DetalleCompraService detalleCompraService;

    @Operation(summary = "Crear detalle para una compra")
    @PostMapping("/compra/{compraId}")
    @PreAuthorize(ROLES_GESTION_COMPRAS)
    public ResponseEntity<DetalleCompraResponseDTO> crear(
            @PathVariable Long compraId,
            @Valid @RequestBody DetalleCompraCreateDTO dto) {
        return new ResponseEntity<>(detalleCompraService.crear(compraId, dto), HttpStatus.CREATED);
    }

    @Operation(summary = "Actualizar detalle")
    @PutMapping("/{id}")
    @PreAuthorize(ROLES_GESTION_COMPRAS)
    public ResponseEntity<DetalleCompraResponseDTO> actualizar(
            @PathVariable Long id,
            @Valid @RequestBody DetalleCompraUpdateDTO dto) {
        return ResponseEntity.ok(detalleCompraService.actualizar(id, dto));
    }

    @Operation(summary = "Obtener detalle por ID")
    @GetMapping("/{id}")
    @PreAuthorize(PERMISO_VER_COMPRAS)
    public ResponseEntity<DetalleCompraResponseDTO> obtenerPorId(@PathVariable Long id) {
        return ResponseEntity.ok(detalleCompraService.obtenerPorId(id));
    }

    @Operation(summary = "Listar detalles por compra")
    @GetMapping("/compra/{compraId}")
    @PreAuthorize(PERMISO_VER_COMPRAS)
    public ResponseEntity<List<DetalleCompraResponseDTO>> listarPorCompra(@PathVariable Long compraId) {
        return ResponseEntity.ok(detalleCompraService.listarPorCompra(compraId));
    }

    @Operation(summary = "Listar compras de un insumo")
    @GetMapping("/insumo/{insumoId}")
    @PreAuthorize(PERMISO_VER_COMPRAS)
    public ResponseEntity<List<DetalleCompraResponseDTO>> listarPorInsumo(@PathVariable Long insumoId) {
        return ResponseEntity.ok(detalleCompraService.listarPorInsumo(insumoId));
    }

    @Operation(summary = "Registrar recepción parcial")
    @PatchMapping("/{id}/recibir")
    @PreAuthorize(ROLES_GESTION_COMPRAS)
    public ResponseEntity<DetalleCompraResponseDTO> recibirParcial(
            @PathVariable Long id,
            @RequestParam Double cantidadRecibida,
            @RequestParam(required = false) String entregadoPor,
            @RequestParam(required = false) String motivoNoRecepcion,
            @RequestParam(required = false) String recibidoPor,
            @RequestParam(required = false) String recepcionId) {
        return ResponseEntity.ok(detalleCompraService.recibirParcial(
                id, cantidadRecibida, entregadoPor, motivoNoRecepcion, recibidoPor, recepcionId));
    }

    @Operation(summary = "Eliminar detalle")
    @DeleteMapping("/{id}")
    @PreAuthorize(ROLES_GESTION_COMPRAS)
    public ResponseEntity<Void> eliminar(@PathVariable Long id) {
        detalleCompraService.eliminar(id);
        return ResponseEntity.noContent().build();
    }
}
