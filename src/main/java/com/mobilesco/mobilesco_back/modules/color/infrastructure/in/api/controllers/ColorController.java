/*
 * PATH (direccion): mobilesco-back/src/main/java/com/mobilesco/mobilesco_back/modules/color/infrastructure/in/api/controllers/ColorController.java
 * AUTOR: Nahum Aguilar
 * NOMBRE DE LA CLASE: ColorController
 * CONTEXTO: Adaptador de entrada HTTP: expone endpoints REST del modulo y delega en contratos de aplicacion.
 * NOTAS: Mantener desacoplamiento por interfaces; evitar dependencias directas a implementaciones concretas.
 */
package com.mobilesco.mobilesco_back.modules.color.infrastructure.in.api.controllers;

import java.util.List;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.data.domain.PageRequest;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.multipart.MultipartFile;

import com.mobilesco.mobilesco_back.config.ApiPaths;
import com.mobilesco.mobilesco_back.modules.color.domain.models.ColorModel;
import com.mobilesco.mobilesco_back.modules.color.infrastructure.in.api.dtos.ColorCreateDTO;
import com.mobilesco.mobilesco_back.modules.color.infrastructure.in.api.dtos.ColorResponseDTO;
import com.mobilesco.mobilesco_back.modules.color.infrastructure.in.api.dtos.ColorUpdateDTO;
import com.mobilesco.mobilesco_back.modules.color.application.usecases.ColorUseCase;
import com.mobilesco.mobilesco_back.modules.shared.infrastructure.sort.TypeSafeSorts;

import jakarta.validation.Valid;

@RestController
@RequestMapping(ApiPaths.COLORES)
public class ColorController {

    private final ColorUseCase colorService;

    public ColorController(ColorUseCase colorService) {
        this.colorService = colorService;
    }

    // ========== CREATE ==========
    
    @PostMapping
    public ResponseEntity<ColorResponseDTO> crear(@Valid @RequestBody ColorCreateDTO dto) {
        ColorResponseDTO creado = colorService.crear(dto);
        return ResponseEntity.status(HttpStatus.CREATED).body(creado);
    }

    // ========== READ ==========
    
    @GetMapping
    public ResponseEntity<?> obtenerTodos(
            @RequestParam(required = false) Boolean activo,
            @RequestParam(required = false) String busqueda,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false, defaultValue = "10") Integer size) {
        if (page != null) {
            int pageNumber = Math.max(page, 0);
            int pageSize = size == null ? 10 : Math.max(1, Math.min(size, 100));
            PageRequest pageable = PageRequest.of(
                    pageNumber,
                    pageSize,
                    TypeSafeSorts.ascWithId(ColorModel.class, ColorModel::getNombre, ColorModel::getId));
            return ResponseEntity.ok(colorService.obtenerPaginado(activo, busqueda, pageable));
        }
        return ResponseEntity.ok(colorService.obtenerTodos());
    }
    
    @GetMapping("/activos")
    public ResponseEntity<List<ColorResponseDTO>> obtenerActivos() {
        return ResponseEntity.ok(colorService.obtenerActivos());
    }

    @GetMapping("/codigo-sugerido")
    public ResponseEntity<Map<String, String>> sugerirCodigo(@RequestParam String nombre) {
        return ResponseEntity.ok(Map.of("codigo", colorService.sugerirCodigo(nombre)));
    }
    
    @GetMapping("/{id}")
    public ResponseEntity<ColorResponseDTO> obtenerPorId(@PathVariable Long id) {
        return ResponseEntity.ok(colorService.obtenerPorId(id));
    }
    
    @GetMapping("/nombre/{nombre}")
    public ResponseEntity<ColorResponseDTO> obtenerPorNombre(@PathVariable String nombre) {
        return ResponseEntity.ok(colorService.obtenerPorNombre(nombre));
    }

    // ========== UPDATE ==========
    
    @PutMapping("/{id}")
    public ResponseEntity<ColorResponseDTO> actualizar(
            @PathVariable Long id,
            @Valid @RequestBody ColorUpdateDTO dto) {
        return ResponseEntity.ok(colorService.actualizar(id, dto));
    }

    /** Sube o reemplaza la foto del color (JPG, PNG o WEBP). */
    @PostMapping(value = "/{id}/imagen", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ColorResponseDTO> subirImagen(
            @PathVariable Long id,
            @RequestParam("archivo") MultipartFile archivo) {
        return ResponseEntity.ok(colorService.actualizarImagen(id, archivo));
    }

    /** Quita la foto: el color vuelve a mostrarse con su hex. */
    @DeleteMapping("/{id}/imagen")
    public ResponseEntity<ColorResponseDTO> eliminarImagen(@PathVariable Long id) {
        return ResponseEntity.ok(colorService.eliminarImagen(id));
    }

    /** Agrega el color a un material, en color sólido. */
    @PutMapping("/{id}/materiales/{materialId}")
    public ResponseEntity<ColorResponseDTO> agregarMaterial(
            @PathVariable Long id,
            @PathVariable Long materialId) {
        return ResponseEntity.ok(colorService.agregarMaterial(id, materialId));
    }

    /** Foto del color en ese material (lo agrega al material si hace falta). */
    @PostMapping(value = "/{id}/materiales/{materialId}/imagen", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ColorResponseDTO> subirImagenMaterial(
            @PathVariable Long id,
            @PathVariable Long materialId,
            @RequestParam("archivo") MultipartFile archivo) {
        return ResponseEntity.ok(colorService.guardarImagenMaterial(id, materialId, archivo));
    }

    /** Quita la foto del color en ese material: queda en color sólido. */
    @DeleteMapping("/{id}/materiales/{materialId}/imagen")
    public ResponseEntity<ColorResponseDTO> eliminarImagenMaterial(
            @PathVariable Long id,
            @PathVariable Long materialId) {
        return ResponseEntity.ok(colorService.eliminarImagenMaterial(id, materialId));
    }

    /** Quita el color del material (si no hay productos con esa combinación). */
    @DeleteMapping("/{id}/materiales/{materialId}")
    public ResponseEntity<ColorResponseDTO> quitarMaterial(
            @PathVariable Long id,
            @PathVariable Long materialId) {
        return ResponseEntity.ok(colorService.quitarMaterial(id, materialId));
    }

    @PatchMapping("/{id}/activar")
    public ResponseEntity<ColorResponseDTO> activar(@PathVariable Long id) {
        return ResponseEntity.ok(colorService.activar(id));
    }

    @PatchMapping("/{id}/desactivar")
    public ResponseEntity<ColorResponseDTO> desactivar(@PathVariable Long id) {
        return ResponseEntity.ok(colorService.desactivar(id));
    }

    // ========== DELETE ==========
    
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> eliminar(@PathVariable Long id) {
        colorService.eliminar(id);
        return ResponseEntity.noContent().build();
    }
}





