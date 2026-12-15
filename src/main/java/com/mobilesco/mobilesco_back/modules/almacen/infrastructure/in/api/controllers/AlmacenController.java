package com.mobilesco.mobilesco_back.modules.almacen.infrastructure.in.api.controllers;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.mobilesco.mobilesco_back.config.ApiPaths;
import com.mobilesco.mobilesco_back.modules.almacen.application.usecases.AcomodoAlmacenService;
import com.mobilesco.mobilesco_back.modules.almacen.application.usecases.AlmacenService;
import com.mobilesco.mobilesco_back.modules.almacen.infrastructure.in.api.dtos.AcomodoAlmacenDTO;
import com.mobilesco.mobilesco_back.modules.almacen.infrastructure.in.api.dtos.AlmacenEstadoUpdateDTO;
import com.mobilesco.mobilesco_back.modules.almacen.infrastructure.in.api.dtos.AlmacenRequestDTO;
import com.mobilesco.mobilesco_back.modules.almacen.infrastructure.in.api.dtos.AlmacenResponseDTO;
import com.mobilesco.mobilesco_back.modules.almacen.infrastructure.in.api.dtos.AnaquelAcomodoDTO;
import com.mobilesco.mobilesco_back.modules.almacen.infrastructure.in.api.dtos.InsumoUbicadoDTO;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

@Tag(name = "Almacenes", description = "Almacenes de insumos distribuidos")
@RestController
@RequestMapping(ApiPaths.ALMACENES)
public class AlmacenController {

    private final AlmacenService almacenService;
    private final AcomodoAlmacenService acomodoService;

    public AlmacenController(AlmacenService almacenService, AcomodoAlmacenService acomodoService) {
        this.almacenService = almacenService;
        this.acomodoService = acomodoService;
    }

    @GetMapping
    @Operation(summary = "Listar almacenes con su resumen de insumos")
    public ResponseEntity<List<AlmacenResponseDTO>> listar(
            @RequestParam(defaultValue = "false") boolean soloActivos) {
        return ResponseEntity.ok(almacenService.listar(soloActivos));
    }

    @PreAuthorize("hasAuthority('VIEW_WAREHOUSES')")
    @GetMapping("/{id}/insumos-ubicados")
    @Operation(summary = "Insumos activos del almacén con su ubicación, para el mapa")
    public ResponseEntity<List<InsumoUbicadoDTO>> insumosUbicados(@PathVariable Long id) {
        return ResponseEntity.ok(almacenService.insumosUbicados(id));
    }

    @PreAuthorize("hasAuthority('VIEW_WAREHOUSES')")
    @GetMapping("/{id}/acomodo")
    @Operation(summary = "Pared o pasillo y orden de los anaqueles en el mapa")
    public ResponseEntity<List<AnaquelAcomodoDTO>> acomodo(@PathVariable Long id) {
        return ResponseEntity.ok(acomodoService.obtener(id));
    }

    @PreAuthorize("hasAuthority('VIEW_WAREHOUSES') and hasAuthority('ACTION_WAREHOUSES_MANAGE')")
    @PutMapping("/{id}/acomodo")
    @Operation(summary = "Guardar el acomodo completo de los anaqueles")
    public ResponseEntity<List<AnaquelAcomodoDTO>> guardarAcomodo(
            @PathVariable Long id, @Valid @RequestBody AcomodoAlmacenDTO dto) {
        return ResponseEntity.ok(acomodoService.guardar(id, dto.anaqueles()));
    }

    @PreAuthorize("hasAuthority('VIEW_WAREHOUSES') and hasAuthority('ACTION_WAREHOUSES_MANAGE')")
    @PostMapping
    @Operation(summary = "Crear almacén")
    public ResponseEntity<AlmacenResponseDTO> crear(@Valid @RequestBody AlmacenRequestDTO dto) {
        return ResponseEntity.status(HttpStatus.CREATED).body(almacenService.crear(dto));
    }

    @PreAuthorize("hasAuthority('VIEW_WAREHOUSES') and hasAuthority('ACTION_WAREHOUSES_MANAGE')")
    @PutMapping("/{id}")
    @Operation(summary = "Actualizar almacén")
    public ResponseEntity<AlmacenResponseDTO> actualizar(
            @PathVariable Long id, @Valid @RequestBody AlmacenRequestDTO dto) {
        return ResponseEntity.ok(almacenService.actualizar(id, dto));
    }

    @PreAuthorize("hasAuthority('VIEW_WAREHOUSES') and hasAuthority('ACTION_WAREHOUSES_MANAGE')")
    @PatchMapping("/{id}/estado")
    @Operation(summary = "Activar o desactivar almacén")
    public ResponseEntity<AlmacenResponseDTO> actualizarEstado(
            @PathVariable Long id, @Valid @RequestBody AlmacenEstadoUpdateDTO dto) {
        return ResponseEntity.ok(almacenService.actualizarEstado(id, dto.getActivo()));
    }
}
