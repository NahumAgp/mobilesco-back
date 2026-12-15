package com.mobilesco.mobilesco_back.modules.insumo.infrastructure.in.api.controllers;

import java.util.List;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.util.StringUtils;

import com.mobilesco.mobilesco_back.config.ApiPaths;
import com.mobilesco.mobilesco_back.dto.common.PageResponseDTO;
import com.mobilesco.mobilesco_back.modules.insumo.domain.enums.TipoInsumo;
import com.mobilesco.mobilesco_back.modules.insumo.infrastructure.in.api.dtos.InsumoCostoCotizacionUpdateDTO;
import com.mobilesco.mobilesco_back.modules.insumo.infrastructure.in.api.dtos.InsumoCostoResponseDTO;
import com.mobilesco.mobilesco_back.modules.insumo.infrastructure.in.api.dtos.InsumoCreateDTO;
import com.mobilesco.mobilesco_back.modules.insumo.infrastructure.in.api.dtos.InsumoEstadoUpdateDTO;
import com.mobilesco.mobilesco_back.modules.insumo.infrastructure.in.api.dtos.InsumoResponseDTO;
import com.mobilesco.mobilesco_back.modules.insumo.infrastructure.in.api.dtos.InsumoUpdateDTO;
import com.mobilesco.mobilesco_back.modules.insumo.application.usecases.ImportacionInsumosService;
import com.mobilesco.mobilesco_back.modules.insumo.application.usecases.InsumoService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@Tag(name = "Insumos", description = "CRUD y gestión de insumos (materia prima)")
@RestController
@RequestMapping(ApiPaths.INSUMOS)
@RequiredArgsConstructor
public class InsumoController {

    private static final String ROLES_GESTION_INSUMOS =
            "hasAuthority('VIEW_INVENTORY') and hasAnyAuthority('ACTION_INVENTORY_CREATE','ACTION_INVENTORY_EDIT','ACTION_INVENTORY_STATUS')";
    private static final String PERMISO_VER_INVENTARIO = "hasAuthority('VIEW_INVENTORY')";
    private static final String PERMISO_GESTION_COSTOS_INSUMOS = "hasAuthority('ACTION_INSUMOS_COSTS')";
    private static final String ACCESO_AJUSTE_MANUAL_STOCK =
            "hasAuthority('VIEW_INVENTORY') and hasAuthority('ACTION_STOCK_ADJUSTMENTS')";

    private final InsumoService insumoService;
    private final ImportacionInsumosService importacionInsumosService;

    @Operation(summary = "Plantilla de Excel para dar de alta o modificar insumos",
            description = "Con conInsumos=true trae el catálogo actual para editarlo")
    @GetMapping("/importacion/plantilla")
    @PreAuthorize(ROLES_GESTION_INSUMOS)
    public ResponseEntity<byte[]> plantillaImportacion(@RequestParam(defaultValue = "false") boolean conInsumos) {
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\""
                        + (conInsumos ? "insumos-para-editar.xlsx" : "plantilla-insumos.xlsx") + "\"")
                .contentType(MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .body(importacionInsumosService.plantilla(conInsumos));
    }

    @Operation(summary = "Revisar una carga de insumos sin guardar nada")
    @PostMapping(value = "/importacion/vista-previa", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize(ROLES_GESTION_INSUMOS)
    public ImportacionInsumosService.Resultado vistaPreviaImportacion(
            @RequestParam("archivo") MultipartFile archivo,
            @RequestParam(defaultValue = "false") boolean ajustarExistencias) {
        return importacionInsumosService.procesar(archivo, false, ajustarExistencias);
    }

    @Operation(summary = "Crear y modificar insumos desde Excel",
            description = "Aplica los renglones sin errores; cada renglón se guarda por separado")
    @PostMapping(value = "/importacion", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize(ROLES_GESTION_INSUMOS)
    public ImportacionInsumosService.Resultado importar(
            @RequestParam("archivo") MultipartFile archivo,
            @RequestParam(defaultValue = "false") boolean ajustarExistencias) {
        return importacionInsumosService.procesar(archivo, true, ajustarExistencias);
    }

    @Operation(summary = "Crear insumo", description = "Crea un nuevo insumo")
    @PostMapping
    @PreAuthorize(ROLES_GESTION_INSUMOS)
    public ResponseEntity<InsumoResponseDTO> crear(@Valid @RequestBody InsumoCreateDTO dto) {
        return new ResponseEntity<>(insumoService.crear(dto), HttpStatus.CREATED);
    }

    @Operation(summary = "Actualizar insumo", description = "Actualiza un insumo existente")
    @PutMapping("/{id}")
    @PreAuthorize(ROLES_GESTION_INSUMOS)
    public ResponseEntity<InsumoResponseDTO> actualizar(
            @PathVariable Long id,
            @Valid @RequestBody InsumoUpdateDTO dto) {
        return ResponseEntity.ok(insumoService.actualizar(id, dto));
    }

    @Operation(summary = "Obtener insumo por ID")
    @GetMapping("/{id}")
    @PreAuthorize(PERMISO_VER_INVENTARIO)
    public ResponseEntity<InsumoResponseDTO> obtenerPorId(@PathVariable Long id) {
        return ResponseEntity.ok(insumoService.obtenerPorId(id));
    }

    @Operation(summary = "Listar todos los insumos")
    @GetMapping
    @PreAuthorize(PERMISO_VER_INVENTARIO)
    public ResponseEntity<?> listar(
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size,
            @RequestParam(required = false) String sortBy,
            @RequestParam(required = false, defaultValue = "asc") String direction,
            @RequestParam(required = false) String busqueda,
            @RequestParam(required = false) Boolean activo,
            @RequestParam(required = false) Boolean stockBajo,
            @RequestParam(required = false) String tipoInsumo,
            @RequestParam(required = false) Long unidadMedidaId,
            @RequestParam(required = false) String ubicacion,
            @RequestParam(required = false) Long almacenId) {
        if (page != null) {
            return ResponseEntity.ok(
                    insumoService.listarPaginado(
                            page, size, sortBy, direction, busqueda, activo, stockBajo,
                            tipoInsumo, unidadMedidaId, ubicacion, almacenId));
        }

        return ResponseEntity.ok(insumoService.listar());
    }

    @Operation(summary = "Listar costos de insumos")
    @GetMapping("/costos")
    @PreAuthorize(PERMISO_GESTION_COSTOS_INSUMOS)
    public ResponseEntity<PageResponseDTO<InsumoCostoResponseDTO>> listarCostos(
            @RequestParam(required = false, defaultValue = "0") Integer page,
            @RequestParam(required = false) Integer size,
            @RequestParam(required = false) String sortBy,
            @RequestParam(required = false) String busqueda,
            @RequestParam(required = false, defaultValue = "asc") String direction) {
        return ResponseEntity.ok(insumoService.listarCostosPaginado(page, size, sortBy, direction, busqueda));
    }

    @Operation(summary = "Capturar el costo de la ultima compra para cotizar")
    @PatchMapping("/{id}/costo-cotizacion")
    @PreAuthorize(PERMISO_GESTION_COSTOS_INSUMOS)
    public ResponseEntity<InsumoCostoResponseDTO> actualizarCostoCotizacion(
            @PathVariable Long id,
            @Valid @RequestBody InsumoCostoCotizacionUpdateDTO dto) {
        return ResponseEntity.ok(insumoService.actualizarCostoCotizacion(id, dto.getCostoCotizacion()));
    }

    @Operation(summary = "Actualizar estado del insumo")
    @PatchMapping("/{id}/estado")
    @PreAuthorize(ROLES_GESTION_INSUMOS)
    public ResponseEntity<InsumoResponseDTO> actualizarEstado(
            @PathVariable Long id,
            @Valid @RequestBody InsumoEstadoUpdateDTO dto) {
        return ResponseEntity.ok(insumoService.actualizarEstado(id, dto.getActivo()));
    }

    @Operation(summary = "Exportar insumos a Excel")
    @GetMapping("/reporte/excel")
    @PreAuthorize(PERMISO_VER_INVENTARIO)
    public ResponseEntity<byte[]> exportarExcel(
            @RequestParam(required = false) Boolean activo,
            @RequestParam(required = false) Boolean stockBajo,
            @RequestParam(required = false) String busqueda,
            @RequestParam(required = false) String sortBy,
            @RequestParam(required = false, defaultValue = "asc") String direction,
            @RequestParam(required = false) String tipoInsumo,
            @RequestParam(required = false) Long unidadMedidaId,
            @RequestParam(required = false) String ubicacion,
            @RequestParam(required = false) Long almacenId) {
        byte[] excel = insumoService.generarReporteExcel(
                activo, stockBajo, busqueda, sortBy, direction, tipoInsumo, unidadMedidaId, ubicacion, almacenId);
        String filename = "insumos.xlsx";

        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + filename + "\"")
                .contentType(MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .body(excel);
    }

    @Operation(summary = "Listar solo insumos activos")
    @GetMapping("/activos")
    @PreAuthorize(PERMISO_VER_INVENTARIO)
    public ResponseEntity<List<InsumoResponseDTO>> listarActivos() {
        return ResponseEntity.ok(insumoService.listarActivos());
    }

    @Operation(summary = "Obtener todos los tipos de insumo")
    @GetMapping("/tipos-insumo")
    @PreAuthorize(PERMISO_VER_INVENTARIO)
    public ResponseEntity<TipoInsumo[]> getTiposInsumo() {
        return ResponseEntity.ok(insumoService.getTodosLosTipos());
    }

    @Operation(summary = "Buscar insumos por nombre")
    @GetMapping("/buscar")
    @PreAuthorize(PERMISO_VER_INVENTARIO)
    public ResponseEntity<List<InsumoResponseDTO>> buscar(
            @RequestParam(required = false) String nombre,
            @RequestParam(required = false) String busqueda,
            @RequestParam(required = false, defaultValue = "true") Boolean soloActivos) {
        String termino = StringUtils.hasText(busqueda) ? busqueda : nombre;
        return ResponseEntity.ok(insumoService.buscar(termino, soloActivos));
    }

    @Operation(summary = "Listar insumos por unidad de medida")
    @GetMapping("/unidad-medida/{unidadMedidaId}")
    @PreAuthorize(PERMISO_VER_INVENTARIO)
    public ResponseEntity<List<InsumoResponseDTO>> listarPorUnidadMedida(@PathVariable Long unidadMedidaId) {
        return ResponseEntity.ok(insumoService.listarPorUnidadMedida(unidadMedidaId));
    }

    @Operation(summary = "Listar insumos con stock bajo (stock actual <= stock mínimo)")
    @GetMapping("/stock-bajo")
    @PreAuthorize(PERMISO_VER_INVENTARIO)
    public ResponseEntity<List<InsumoResponseDTO>> listarStockBajo() {
        return ResponseEntity.ok(insumoService.listarStockBajo());
    }

    @Operation(summary = "Ajustar stock manualmente", description = "Entrada o salida de stock con motivo")
    @PostMapping("/{id}/ajustar-stock")
    @PreAuthorize(ACCESO_AJUSTE_MANUAL_STOCK)
    public ResponseEntity<InsumoResponseDTO> ajustarStock(
            @PathVariable Long id,
            @RequestParam Double cantidad,
            @RequestParam String tipo,      // "ENTRADA" o "SALIDA"
            @RequestParam(required = false) String motivo) {
        return ResponseEntity.ok(insumoService.ajustarStock(id, cantidad, tipo, motivo));
    }

    @Operation(summary = "Eliminar insumo", description = "Elimina definitivamente un insumo sin asociaciones")
    @DeleteMapping("/{id}")
    @PreAuthorize(ROLES_GESTION_INSUMOS)
    public ResponseEntity<Void> eliminar(@PathVariable Long id) {
        insumoService.eliminar(id);
        return ResponseEntity.noContent().build();
    }
}
