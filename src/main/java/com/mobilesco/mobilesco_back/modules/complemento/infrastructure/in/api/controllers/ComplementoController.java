package com.mobilesco.mobilesco_back.modules.complemento.infrastructure.in.api.controllers;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.mobilesco.mobilesco_back.config.ApiPaths;
import com.mobilesco.mobilesco_back.modules.complemento.application.usecases.ComplementoService;
import com.mobilesco.mobilesco_back.modules.complemento.infrastructure.in.api.dtos.ComplementoModeloRequestDTO;
import com.mobilesco.mobilesco_back.modules.complemento.infrastructure.in.api.dtos.ComplementoModeloResponseDTO;
import com.mobilesco.mobilesco_back.modules.complemento.infrastructure.in.api.dtos.ComplementoTipoRequestDTO;
import com.mobilesco.mobilesco_back.modules.complemento.infrastructure.in.api.dtos.ComplementoTipoResponseDTO;

import jakarta.validation.Valid;

/** Complementos de producto: /tipos para PALETA, ASIENTO...; la raíz para los modelos de cada tipo. */
@RestController
@RequestMapping(ApiPaths.COMPLEMENTOS_PRODUCTO)
public class ComplementoController {

    private final ComplementoService service;

    public ComplementoController(ComplementoService service) {
        this.service = service;
    }

    @GetMapping("/tipos")
    public ResponseEntity<List<ComplementoTipoResponseDTO>> listarTipos() {
        return ResponseEntity.ok(service.listarTipos());
    }

    @GetMapping("/tipos/{id}")
    public ResponseEntity<ComplementoTipoResponseDTO> obtenerTipo(@PathVariable Long id) {
        return ResponseEntity.ok(service.obtenerTipo(id));
    }

    @PostMapping("/tipos")
    public ResponseEntity<ComplementoTipoResponseDTO> crearTipo(@Valid @RequestBody ComplementoTipoRequestDTO dto) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.crearTipo(dto));
    }

    @PutMapping("/tipos/{id}")
    public ResponseEntity<ComplementoTipoResponseDTO> actualizarTipo(@PathVariable Long id,
            @Valid @RequestBody ComplementoTipoRequestDTO dto) {
        return ResponseEntity.ok(service.actualizarTipo(id, dto));
    }

    @PatchMapping("/tipos/{id}/activar")
    public ResponseEntity<ComplementoTipoResponseDTO> activarTipo(@PathVariable Long id) {
        return ResponseEntity.ok(service.cambiarEstadoTipo(id, true));
    }

    @PatchMapping("/tipos/{id}/desactivar")
    public ResponseEntity<ComplementoTipoResponseDTO> desactivarTipo(@PathVariable Long id) {
        return ResponseEntity.ok(service.cambiarEstadoTipo(id, false));
    }

    @DeleteMapping("/tipos/{id}")
    public ResponseEntity<Void> eliminarTipo(@PathVariable Long id) {
        service.eliminarTipo(id);
        return ResponseEntity.noContent().build();
    }

    @GetMapping
    public ResponseEntity<List<ComplementoModeloResponseDTO>> listarModelos() {
        return ResponseEntity.ok(service.listarModelos());
    }

    @GetMapping("/activos")
    public ResponseEntity<List<ComplementoModeloResponseDTO>> listarModelosActivos() {
        return ResponseEntity.ok(service.listarModelosActivos());
    }

    @GetMapping("/{id}")
    public ResponseEntity<ComplementoModeloResponseDTO> obtenerModelo(@PathVariable Long id) {
        return ResponseEntity.ok(service.obtenerModelo(id));
    }

    @PostMapping
    public ResponseEntity<ComplementoModeloResponseDTO> crearModelo(@Valid @RequestBody ComplementoModeloRequestDTO dto) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.crearModelo(dto));
    }

    @PutMapping("/{id}")
    public ResponseEntity<ComplementoModeloResponseDTO> actualizarModelo(@PathVariable Long id,
            @Valid @RequestBody ComplementoModeloRequestDTO dto) {
        return ResponseEntity.ok(service.actualizarModelo(id, dto));
    }

    @PatchMapping("/{id}/activar")
    public ResponseEntity<ComplementoModeloResponseDTO> activarModelo(@PathVariable Long id) {
        return ResponseEntity.ok(service.cambiarEstadoModelo(id, true));
    }

    @PatchMapping("/{id}/desactivar")
    public ResponseEntity<ComplementoModeloResponseDTO> desactivarModelo(@PathVariable Long id) {
        return ResponseEntity.ok(service.cambiarEstadoModelo(id, false));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> eliminarModelo(@PathVariable Long id) {
        service.eliminarModelo(id);
        return ResponseEntity.noContent().build();
    }
}
