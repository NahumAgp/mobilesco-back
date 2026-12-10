/*
 * PATH (direccion): mobilesco-back/src/main/java/com/mobilesco/mobilesco_back/modules/producto/infrastructure/in/api/controllers/ProductoBomController.java
 * AUTOR: Nahum Aguilar
 * NOMBRE DE LA CLASE: ProductoBomController
 * CONTEXTO: Controlador REST BOM para insumos y operaciones del modulo Producto.
 * NOTAS: Coordina endpoints de composicion de producto.
 */
package com.mobilesco.mobilesco_back.modules.producto.infrastructure.in.api.controllers;

import java.util.List;

import org.springframework.data.domain.PageRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.mobilesco.mobilesco_back.config.ApiPaths;
import com.mobilesco.mobilesco_back.modules.insumo.domain.models.InsumoModel;
import com.mobilesco.mobilesco_back.modules.producto.domain.models.ProductoInsumoModel;
import com.mobilesco.mobilesco_back.modules.producto.domain.models.ProductoOperacionModel;
import com.mobilesco.mobilesco_back.modules.producto.infrastructure.in.api.dtos.AplicacionVariantesResponseDTO;
import com.mobilesco.mobilesco_back.modules.producto.infrastructure.in.api.dtos.AplicarInsumosVariantesDTO;
import com.mobilesco.mobilesco_back.modules.producto.infrastructure.in.api.dtos.AplicarOperacionesVariantesDTO;
import com.mobilesco.mobilesco_back.modules.producto.infrastructure.in.api.dtos.PegarEstructuraResponseDTO;
import com.mobilesco.mobilesco_back.modules.producto.infrastructure.in.api.dtos.PegarInsumosDTO;
import com.mobilesco.mobilesco_back.modules.producto.infrastructure.in.api.dtos.PegarOperacionesDTO;
import com.mobilesco.mobilesco_back.modules.producto.infrastructure.in.api.dtos.ProductoOperacionCreateDTO;
import com.mobilesco.mobilesco_back.modules.producto.infrastructure.in.api.dtos.ProductoOperacionResponseDTO;
import com.mobilesco.mobilesco_back.modules.producto.infrastructure.in.api.dtos.ProductoInsumoCreateDTO;
import com.mobilesco.mobilesco_back.modules.producto.infrastructure.in.api.dtos.ProductoInsumoResponseDTO;
import com.mobilesco.mobilesco_back.modules.producto.infrastructure.in.api.dtos.AplicacionInsumosNivelResponseDTO;
import com.mobilesco.mobilesco_back.modules.producto.infrastructure.in.api.dtos.AplicacionOperacionesNivelResponseDTO;
import com.mobilesco.mobilesco_back.modules.producto.application.usecases.ProductoInsumoService;
import com.mobilesco.mobilesco_back.modules.producto.application.usecases.ProductoOperacionService;
import com.mobilesco.mobilesco_back.modules.shared.infrastructure.sort.TypeSafeSorts;

import jakarta.validation.Valid;

@RestController
@RequestMapping(ApiPaths.PRODUCTOS + "/{productoId}")
public class ProductoBomController {

    private final ProductoInsumoService productoInsumoService;
    private final ProductoOperacionService productoOperacionService;

    public ProductoBomController(ProductoInsumoService productoInsumoService,
                                 ProductoOperacionService productoOperacionService) {
        this.productoInsumoService = productoInsumoService;
        this.productoOperacionService = productoOperacionService;
    }

    @GetMapping("/insumos")
    public ResponseEntity<?> listarInsumos(
            @PathVariable Long productoId,
            @RequestParam(required = false) Integer page,
            @RequestParam(defaultValue = "10") Integer size) {
        if (page != null) {
            PageRequest pageable = PageRequest.of(
                    Math.max(page, 0),
                    Math.max(size == null ? 10 : size, 1),
                    TypeSafeSorts.ascNestedWithId(
                            ProductoInsumoModel.class,
                            ProductoInsumoModel::getInsumo,
                            InsumoModel::getNombre,
                            ProductoInsumoModel::getId)
            );
            return ResponseEntity.ok(productoInsumoService.listarPorProductoPaginado(productoId, pageable));
        }
        return ResponseEntity.ok(productoInsumoService.listarPorProducto(productoId));
    }

    @PostMapping("/insumos")
    public ResponseEntity<ProductoInsumoResponseDTO> agregarInsumo(
            @PathVariable Long productoId,
            @Valid @RequestBody ProductoInsumoCreateDTO dto) {
        return ResponseEntity.ok(productoInsumoService.agregarInsumoAProducto(productoId, dto));
    }

    @PostMapping("/insumos/masivo")
    public ResponseEntity<List<ProductoInsumoResponseDTO>> agregarInsumosMasivo(
            @PathVariable Long productoId,
            @RequestBody List<@Valid ProductoInsumoCreateDTO> insumos) {
        return ResponseEntity.ok(productoInsumoService.agregarInsumosMasivo(productoId, insumos));
    }

    @PutMapping("/insumos/{insumoId}")
    public ResponseEntity<ProductoInsumoResponseDTO> actualizarInsumo(
            @PathVariable Long productoId,
            @PathVariable Long insumoId,
            @Valid @RequestBody ProductoInsumoCreateDTO dto) {
        return ResponseEntity.ok(productoInsumoService.actualizarInsumo(productoId, insumoId, dto));
    }

    @PutMapping("/insumos/aplicar-mismo-nivel")
    public ResponseEntity<AplicacionInsumosNivelResponseDTO> aplicarCantidadesMismoNivel(
            @PathVariable Long productoId,
            @RequestBody List<@Valid ProductoInsumoCreateDTO> insumos) {
        return ResponseEntity.ok(productoInsumoService.aplicarCantidadesMismoNivel(productoId, insumos));
    }

    @PutMapping("/insumos/aplicar-variantes")
    public ResponseEntity<AplicacionVariantesResponseDTO> aplicarInsumosAVariantes(
            @PathVariable Long productoId,
            @Valid @RequestBody AplicarInsumosVariantesDTO dto) {
        return ResponseEntity.ok(productoInsumoService.aplicarAVariantes(productoId, dto));
    }

    @PutMapping("/insumos/pegar")
    public ResponseEntity<PegarEstructuraResponseDTO> pegarInsumos(
            @PathVariable Long productoId,
            @Valid @RequestBody PegarInsumosDTO dto) {
        return ResponseEntity.ok(productoInsumoService.pegarInsumos(productoId, dto));
    }

    @DeleteMapping("/insumos/{insumoId}")
    public ResponseEntity<Void> eliminarInsumo(
            @PathVariable Long productoId,
            @PathVariable Long insumoId) {
        productoInsumoService.eliminarInsumoDeProducto(productoId, insumoId);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/operaciones")
    public ResponseEntity<?> listarOperaciones(
            @PathVariable Long productoId,
            @RequestParam(required = false) Integer page,
            @RequestParam(defaultValue = "10") Integer size) {
        if (page != null) {
            PageRequest pageable = PageRequest.of(
                    Math.max(page, 0),
                    Math.max(size == null ? 10 : size, 1),
                    TypeSafeSorts.ascWithId(ProductoOperacionModel.class, ProductoOperacionModel::getOrden, ProductoOperacionModel::getId)
            );
            return ResponseEntity.ok(productoOperacionService.listarPorProductoPaginado(productoId, pageable));
        }
        return ResponseEntity.ok(productoOperacionService.listarPorProducto(productoId));
    }

    @PostMapping("/operaciones/masivo")
    public ResponseEntity<List<ProductoOperacionResponseDTO>> agregarOperacionesMasivo(
            @PathVariable Long productoId,
            @RequestBody List<@Valid ProductoOperacionCreateDTO> operaciones) {
        return ResponseEntity.ok(productoOperacionService.agregarOperacionesMasivo(productoId, operaciones));
    }

    @DeleteMapping("/operaciones/{operacionId}")
    public ResponseEntity<Void> eliminarOperacion(
            @PathVariable Long productoId,
            @PathVariable Long operacionId) {
        productoOperacionService.eliminarOperacionDeProducto(productoId, operacionId);
        return ResponseEntity.noContent().build();
    }

    @PutMapping("/operaciones/{operacionId}")
    public ResponseEntity<ProductoOperacionResponseDTO> actualizarOperacion(
            @PathVariable Long productoId,
            @PathVariable Long operacionId,
            @Valid @RequestBody ProductoOperacionCreateDTO dto) {
        return ResponseEntity.ok(productoOperacionService.actualizarOperacion(productoId, operacionId, dto));
    }

    @PutMapping("/operaciones/aplicar-mismo-nivel")
    public ResponseEntity<AplicacionOperacionesNivelResponseDTO> aplicarOperacionesMismoNivel(
            @PathVariable Long productoId,
            @RequestBody List<@Valid ProductoOperacionCreateDTO> operaciones) {
        return ResponseEntity.ok(productoOperacionService.aplicarCantidadesMismoNivel(productoId, operaciones));
    }

    @PutMapping("/operaciones/aplicar-variantes")
    public ResponseEntity<AplicacionVariantesResponseDTO> aplicarOperacionesAVariantes(
            @PathVariable Long productoId,
            @Valid @RequestBody AplicarOperacionesVariantesDTO dto) {
        return ResponseEntity.ok(productoOperacionService.aplicarAVariantes(productoId, dto));
    }

    @PutMapping("/operaciones/pegar")
    public ResponseEntity<PegarEstructuraResponseDTO> pegarOperaciones(
            @PathVariable Long productoId,
            @Valid @RequestBody PegarOperacionesDTO dto) {
        return ResponseEntity.ok(productoOperacionService.pegarOperaciones(productoId, dto));
    }

    @PutMapping("/operaciones/reordenar")
    public ResponseEntity<Void> reordenarOperaciones(
            @PathVariable Long productoId,
            @RequestBody List<Long> operacionesIds) {
        productoOperacionService.reordenarOperaciones(productoId, operacionesIds);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/costo-operaciones")
    public ResponseEntity<Double> calcularCostoOperaciones(@PathVariable Long productoId) {
        return ResponseEntity.ok(productoOperacionService.calcularCostoTotalOperaciones(productoId));
    }
}
