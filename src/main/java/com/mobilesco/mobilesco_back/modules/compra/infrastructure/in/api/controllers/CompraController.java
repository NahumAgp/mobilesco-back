package com.mobilesco.mobilesco_back.modules.compra.infrastructure.in.api.controllers;

import java.time.LocalDate;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import org.springframework.data.domain.PageRequest;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpHeaders;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.mobilesco.mobilesco_back.config.ApiPaths;
import com.mobilesco.mobilesco_back.modules.compra.domain.models.CompraModel;
import com.mobilesco.mobilesco_back.modules.compra.infrastructure.in.api.dtos.CompraCreateDTO;
import com.mobilesco.mobilesco_back.modules.compra.infrastructure.in.api.dtos.CompraResponseDTO;
import com.mobilesco.mobilesco_back.modules.compra.infrastructure.in.api.dtos.CompraReporteFilaDTO;
import com.mobilesco.mobilesco_back.modules.compra.infrastructure.in.api.dtos.ComprobanteCargadoDTO;
import com.mobilesco.mobilesco_back.modules.compra.infrastructure.in.api.dtos.CompraUpdateDTO;
import com.mobilesco.mobilesco_back.modules.compra.infrastructure.in.api.dtos.PrecioAnteriorCompraDTO;
import com.mobilesco.mobilesco_back.modules.compra.application.usecases.CompraService;
import com.mobilesco.mobilesco_back.modules.compra.application.usecases.CompraReporteService;
import com.mobilesco.mobilesco_back.modules.compra.application.usecases.ComprobanteCompraService;
import com.mobilesco.mobilesco_back.modules.shared.infrastructure.sort.TypeSafeSorts;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@Tag(name = "Compras", description = "Gestión de compras de insumos")
@RestController
@RequestMapping(ApiPaths.COMPRAS)
@RequiredArgsConstructor
public class CompraController {

    private static final String PERMISO_VER_COMPRAS = "hasAuthority('VIEW_PURCHASES')";
    private static final String ROLES_GESTION_COMPRAS = "hasAuthority('VIEW_PURCHASES') and hasAnyAuthority('ACTION_PURCHASES_CREATE','ACTION_PURCHASES_EDIT')";
    private static final String PERMISO_RECIBIR_COMPRAS = "hasAuthority('VIEW_PURCHASES') and hasAnyAuthority('ACTION_PURCHASES_RECEIVE','ACTION_WAREHOUSE_RECEIPTS_RECEIVE')";
    private static final String ROLES_ELIMINAR_COMPRAS = "hasAuthority('VIEW_PURCHASES') and hasAuthority('ACTION_PURCHASES_DELETE')";

    private final CompraService compraService;
    private final CompraReporteService compraReporteService;
    private final ComprobanteCompraService comprobanteCompraService;

    @Operation(summary = "Cargar comprobante antes de registrar una compra")
    @PostMapping(value = "/comprobante", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize(ROLES_GESTION_COMPRAS)
    public ResponseEntity<ComprobanteCargadoDTO> subirComprobante(@RequestParam("archivo") MultipartFile archivo) {
        return ResponseEntity.ok(comprobanteCompraService.subir(archivo));
    }

    @Operation(summary = "Consultar el comprobante asociado a una compra")
    @GetMapping("/{id}/comprobante")
    @PreAuthorize(PERMISO_VER_COMPRAS)
    public ResponseEntity<byte[]> obtenerComprobante(@PathVariable Long id) {
        var comprobante = comprobanteCompraService.obtenerDeCompra(id);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(comprobante.getTipo()))
                .contentLength(comprobante.getContenido().length)
                .cacheControl(CacheControl.noStore())
                .header("X-Content-Type-Options", "nosniff")
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.inline().filename(comprobante.getNombre(), StandardCharsets.UTF_8).build().toString())
                .body(comprobante.getContenido());
    }

    @Operation(summary = "Consultar el último precio de compra por insumo")
    @GetMapping("/precios-anteriores")
    @PreAuthorize(PERMISO_VER_COMPRAS)
    public ResponseEntity<Map<Long, PrecioAnteriorCompraDTO>> obtenerPreciosAnteriores(
            @RequestParam List<Long> insumoIds) {
        return ResponseEntity.ok(compraService.obtenerPreciosAnteriores(insumoIds));
    }

    @Operation(summary = "Crear nueva compra")
    @PostMapping
    @PreAuthorize(ROLES_GESTION_COMPRAS)
    public ResponseEntity<CompraResponseDTO> crear(@Valid @RequestBody CompraCreateDTO dto) {
        return new ResponseEntity<>(compraService.crear(dto), HttpStatus.CREATED);
    }

    @Operation(summary = "Actualizar compra")
    @PutMapping("/{id}")
    @PreAuthorize(ROLES_GESTION_COMPRAS)
    public ResponseEntity<CompraResponseDTO> actualizar(
            @PathVariable Long id,
            @Valid @RequestBody CompraUpdateDTO dto) {
        return ResponseEntity.ok(compraService.actualizar(id, dto));
    }

    @Operation(summary = "Recibir compra (actualiza stock)")
    @PostMapping("/{id}/recibir")
    @PreAuthorize(PERMISO_RECIBIR_COMPRAS)
    public ResponseEntity<CompraResponseDTO> recibirCompra(@PathVariable Long id) {
        return ResponseEntity.ok(compraService.recibirCompra(id));
    }

    @Operation(summary = "Confirmar compra en borrador")
    @PostMapping("/{id}/confirmar-borrador")
    @PreAuthorize("hasAuthority('VIEW_PURCHASES') and hasAuthority('ACTION_PURCHASES_CREATE')")
    public ResponseEntity<CompraResponseDTO> confirmarBorrador(@PathVariable Long id) {
        return ResponseEntity.ok(compraService.confirmarBorrador(id));
    }

    @Operation(summary = "Cancelar compra")
    @PostMapping("/{id}/cancelar")
    @PreAuthorize(ROLES_GESTION_COMPRAS)
    public ResponseEntity<CompraResponseDTO> cancelarCompra(
            @PathVariable Long id,
            @RequestParam String motivo) {
        return ResponseEntity.ok(compraService.cancelarCompra(id, motivo));
    }

    @Operation(summary = "Obtener compra por ID")
    @GetMapping("/{id}")
    @PreAuthorize(PERMISO_VER_COMPRAS)
    public ResponseEntity<CompraResponseDTO> obtenerPorId(@PathVariable Long id) {
        return ResponseEntity.ok(compraService.obtenerPorId(id));
    }

    @Operation(summary = "Listar todas las compras")
    @GetMapping
    @PreAuthorize(PERMISO_VER_COMPRAS)
    public ResponseEntity<?> listar(
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size,
            @RequestParam(required = false) String busqueda,
            @RequestParam(required = false) String estado,
            @RequestParam(required = false) String proveedor,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fechaInicio,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fechaFin) {
        if (page == null && size == null) {
            return ResponseEntity.ok(compraService.listar());
        }

        int pageNumber = page != null && page >= 0 ? page : 0;
        int pageSize = size != null && size > 0 ? Math.min(size, 100) : 10;
        PageRequest pageable = PageRequest.of(
                pageNumber,
                pageSize,
                TypeSafeSorts.descWithId(CompraModel.class, CompraModel::getFechaCompra, CompraModel::getId));

        return ResponseEntity.ok(compraService.listarPaginado(
                busqueda,
                estado,
                proveedor,
                fechaInicio,
                fechaFin,
                pageable));
    }

    @Operation(summary = "Consultar todas las filas del reporte de compras con los filtros activos")
    @GetMapping("/reporte/datos")
    @PreAuthorize(PERMISO_VER_COMPRAS)
    public ResponseEntity<List<CompraReporteFilaDTO>> datosReporte(
            @RequestParam(required = false) String busqueda,
            @RequestParam(required = false) String estado,
            @RequestParam(required = false) String proveedor,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fechaInicio,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fechaFin) {
        return ResponseEntity.ok(compraReporteService.listarFilas(
                busqueda, estado, proveedor, fechaInicio, fechaFin));
    }

    @Operation(summary = "Exportar todas las compras filtradas a Excel")
    @GetMapping("/reporte/excel")
    @PreAuthorize(PERMISO_VER_COMPRAS)
    public ResponseEntity<byte[]> exportarExcel(
            @RequestParam(required = false) String busqueda,
            @RequestParam(required = false) String estado,
            @RequestParam(required = false) String proveedor,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fechaInicio,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fechaFin) {
        byte[] excel = compraReporteService.generarExcel(compraReporteService.listarFilas(
                busqueda, estado, proveedor, fechaInicio, fechaFin));
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"reporte-compras.xlsx\"")
                .contentType(MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .body(excel);
    }

    @Operation(summary = "Listar compras por proveedor")
    @GetMapping("/proveedor/{proveedorId}")
    @PreAuthorize(PERMISO_VER_COMPRAS)
    public ResponseEntity<List<CompraResponseDTO>> listarPorProveedor(@PathVariable Long proveedorId) {
        return ResponseEntity.ok(compraService.listarPorProveedor(proveedorId));
    }

    @Operation(summary = "Listar compras por estado")
    @GetMapping("/estado/{estado}")
    @PreAuthorize(PERMISO_VER_COMPRAS)
    public ResponseEntity<List<CompraResponseDTO>> listarPorEstado(@PathVariable String estado) {
        return ResponseEntity.ok(compraService.listarPorEstado(estado));
    }

    @Operation(summary = "Listar compras por rango de fechas")
    @GetMapping("/rango-fechas")
    @PreAuthorize(PERMISO_VER_COMPRAS)
    public ResponseEntity<List<CompraResponseDTO>> listarPorRangoFechas(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fechaInicio,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fechaFin) {
        return ResponseEntity.ok(compraService.listarPorRangoFechas(fechaInicio, fechaFin));
    }

    @Operation(summary = "Buscar compras por folio")
    @GetMapping("/buscar")
    @PreAuthorize(PERMISO_VER_COMPRAS)
    public ResponseEntity<List<CompraResponseDTO>> buscarPorFolio(@RequestParam String folio) {
        return ResponseEntity.ok(compraService.buscarPorFolio(folio));
    }

    @Operation(summary = "Eliminar compra (desactivar)")
    @DeleteMapping("/{id}")
    @PreAuthorize(ROLES_ELIMINAR_COMPRAS)
    public ResponseEntity<Void> eliminar(@PathVariable Long id) {
        compraService.eliminar(id);
        return ResponseEntity.noContent().build();
    }
}
