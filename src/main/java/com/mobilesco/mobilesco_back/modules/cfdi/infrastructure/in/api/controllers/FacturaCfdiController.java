package com.mobilesco.mobilesco_back.modules.cfdi.infrastructure.in.api.controllers;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.ExceptionHandler;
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

import com.mobilesco.mobilesco_back.config.ApiPaths;
import com.mobilesco.mobilesco_back.modules.cfdi.application.parser.CfdiXmlParser;
import com.mobilesco.mobilesco_back.modules.cfdi.application.usecases.EquivalenciaService;
import com.mobilesco.mobilesco_back.modules.cfdi.application.usecases.FacturaCfdiImportacionService;
import com.mobilesco.mobilesco_back.modules.cfdi.application.usecases.FacturaCfdiService;
import com.mobilesco.mobilesco_back.modules.cfdi.domain.models.FacturaCfdiModel;
import com.mobilesco.mobilesco_back.modules.cfdi.domain.models.InsumoProveedorEquivalenciaModel;
import com.mobilesco.mobilesco_back.modules.cfdi.infrastructure.in.api.dtos.CfdiDtos;
import com.mobilesco.mobilesco_back.modules.shared.infrastructure.sort.TypeSafeSorts;
import com.mobilesco.mobilesco_back.modules.shared.application.exceptions.ValidationException;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Tag(name = "Facturas CFDI", description = "Importación de CFDI, conciliación de conceptos y equivalencias")
@RestController
@RequestMapping(ApiPaths.CFDI)
@RequiredArgsConstructor
public class FacturaCfdiController {

    private static final String VER = "hasAuthority('VIEW_CFDI_INVOICES')";
    private static final String IMPORTAR = VER + " and hasAuthority('ACTION_CFDI_IMPORT')";
    private static final String CONCILIAR = VER + " and hasAuthority('ACTION_CFDI_RECONCILE')";
    private static final String GENERAR_COMPRA = CONCILIAR + " and hasAuthority('ACTION_PURCHASES_CREATE')";
    private static final String VINCULAR_COMPRA = CONCILIAR + " and hasAuthority('ACTION_PURCHASES_EDIT')";
    private static final int MAX_ARCHIVOS = 20;

    private final FacturaCfdiImportacionService importacionService;
    private final FacturaCfdiService facturaService;
    private final EquivalenciaService equivalenciaService;

    @Operation(summary = "Importar uno o varios CFDI 4.0 (XML). No modifica inventario.")
    @PostMapping(value = "/facturas/importar", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize(IMPORTAR)
    public ResponseEntity<List<CfdiDtos.ResultadoImportacion>> importar(@RequestParam("archivos") List<MultipartFile> archivos) {
        if (archivos == null || archivos.isEmpty()) {
            throw new ValidationException("Selecciona al menos un archivo XML");
        }
        if (archivos.size() > MAX_ARCHIVOS) {
            throw new ValidationException("Puedes importar hasta " + MAX_ARCHIVOS + " archivos a la vez");
        }
        List<CfdiDtos.ResultadoImportacion> resultados = new ArrayList<>();
        for (MultipartFile archivo : archivos) {
            String nombre = archivo.getOriginalFilename();
            try {
                if (archivo.getSize() > CfdiXmlParser.MAX_BYTES) {
                    throw new ValidationException("El XML no puede superar 2 MB");
                }
                // Cada archivo se procesa en su propia transacción: un error no revierte los demás.
                resultados.add(importacionService.importar(archivo.getBytes(), nombre));
            } catch (ValidationException e) {
                resultados.add(CfdiDtos.ResultadoImportacion.error(nombre, e.getMessage()));
            } catch (DataIntegrityViolationException e) {
                resultados.add(CfdiDtos.ResultadoImportacion.error(nombre,
                        "La factura se registró al mismo tiempo desde otra sesión; vuelve a cargarla para confirmar"));
            } catch (IOException e) {
                resultados.add(CfdiDtos.ResultadoImportacion.error(nombre, "No se pudo leer el archivo"));
            } catch (RuntimeException e) {
                log.error("Error inesperado al importar CFDI {}", nombre, e);
                resultados.add(CfdiDtos.ResultadoImportacion.error(nombre, "Error inesperado al procesar el archivo"));
            }
        }
        return ResponseEntity.ok(resultados);
    }

    @Operation(summary = "Buscar facturas importadas")
    @GetMapping("/facturas")
    @PreAuthorize(VER)
    public ResponseEntity<Page<CfdiDtos.FacturaResumen>> buscar(
            @RequestParam(required = false) String busqueda,
            @RequestParam(required = false) String estado,
            @RequestParam(required = false) String estadoSat,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        PageRequest pageable = PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 100),
                TypeSafeSorts.descWithId(FacturaCfdiModel.class, FacturaCfdiModel::getFechaImportacion, FacturaCfdiModel::getId));
        return ResponseEntity.ok(facturaService.buscar(busqueda, estado, estadoSat, pageable));
    }

    @Operation(summary = "Detalle de factura con conceptos, historial y compras abiertas del proveedor")
    @GetMapping("/facturas/{id}")
    @PreAuthorize(VER)
    public ResponseEntity<CfdiDtos.FacturaDetalle> obtener(@PathVariable Long id) {
        return ResponseEntity.ok(facturaService.obtener(id));
    }

    @Operation(summary = "Descargar el XML original")
    @GetMapping("/facturas/{id}/xml")
    @PreAuthorize(VER)
    public ResponseEntity<byte[]> descargarXml(@PathVariable Long id) {
        var factura = facturaService.obtenerXml(id);
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_XML)
                .cacheControl(CacheControl.noStore())
                .header("X-Content-Type-Options", "nosniff")
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename(factura.getUuid() + ".xml", StandardCharsets.UTF_8).build().toString())
                .body(factura.getXmlContenido());
    }

    @Operation(summary = "Facturas vinculadas a una compra")
    @GetMapping("/facturas/compra/{compraId}")
    @PreAuthorize(VER)
    public ResponseEntity<List<CfdiDtos.FacturaResumen>> porCompra(@PathVariable Long compraId) {
        return ResponseEntity.ok(facturaService.listarPorCompra(compraId));
    }

    @Operation(summary = "Asignar el proveedor del catálogo a la factura")
    @PutMapping("/facturas/{id}/proveedor")
    @PreAuthorize(CONCILIAR)
    public ResponseEntity<CfdiDtos.FacturaDetalle> asignarProveedor(
            @PathVariable Long id, @Valid @RequestBody CfdiDtos.AsignarProveedorRequest request) {
        return ResponseEntity.ok(facturaService.asignarProveedor(id, request.proveedorId()));
    }

    @Operation(summary = "Recalcular sugerencias, opcionalmente contra una orden de compra")
    @PostMapping("/facturas/{id}/sugerencias")
    @PreAuthorize(CONCILIAR)
    public ResponseEntity<CfdiDtos.FacturaDetalle> sugerir(
            @PathVariable Long id, @RequestBody(required = false) CfdiDtos.SugerirRequest request) {
        return ResponseEntity.ok(facturaService.sugerir(id, request == null ? null : request.compraId()));
    }

    @Operation(summary = "Confirmar, ignorar o regresar a pendiente un concepto")
    @PutMapping("/facturas/{id}/conceptos/{conceptoId}")
    @PreAuthorize(CONCILIAR)
    public ResponseEntity<CfdiDtos.Concepto> conciliarConcepto(
            @PathVariable Long id, @PathVariable Long conceptoId,
            @Valid @RequestBody CfdiDtos.ConciliarConceptoRequest request) {
        return ResponseEntity.ok(facturaService.conciliarConcepto(id, conceptoId, request));
    }

    @Operation(summary = "Generar compra directa (sin orden previa), pendiente de recepción")
    @PostMapping("/facturas/{id}/generar-compra")
    @PreAuthorize(GENERAR_COMPRA)
    public ResponseEntity<CfdiDtos.ResultadoCompra> generarCompra(
            @PathVariable Long id, @Valid @RequestBody CfdiDtos.GenerarCompraRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(facturaService.generarCompra(id, request));
    }

    @Operation(summary = "Vincular la factura con una compra u orden existente")
    @PostMapping("/facturas/{id}/vincular-compra")
    @PreAuthorize(VINCULAR_COMPRA)
    public ResponseEntity<CfdiDtos.ResultadoCompra> vincularCompra(
            @PathVariable Long id, @Valid @RequestBody CfdiDtos.VincularCompraRequest request) {
        return ResponseEntity.ok(facturaService.vincularCompra(id, request.compraId()));
    }

    @Operation(summary = "Registrar el estado fiscal verificado ante el SAT")
    @PostMapping("/facturas/{id}/estado-sat")
    @PreAuthorize(CONCILIAR)
    public ResponseEntity<CfdiDtos.FacturaDetalle> estadoSat(
            @PathVariable Long id, @Valid @RequestBody CfdiDtos.EstadoSatRequest request) {
        return ResponseEntity.ok(facturaService.registrarEstadoSat(id, request));
    }

    @Operation(summary = "Buscar equivalencias proveedor → insumo")
    @GetMapping("/equivalencias")
    @PreAuthorize(VER)
    public ResponseEntity<Page<CfdiDtos.Equivalencia>> equivalencias(
            @RequestParam(required = false) Long proveedorId,
            @RequestParam(required = false) Long insumoId,
            @RequestParam(required = false) String estado,
            @RequestParam(required = false) String busqueda,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        PageRequest pageable = PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 100),
                TypeSafeSorts.descWithId(InsumoProveedorEquivalenciaModel.class, InsumoProveedorEquivalenciaModel::getFechaAprobacion, InsumoProveedorEquivalenciaModel::getId));
        return ResponseEntity.ok(equivalenciaService.buscar(proveedorId, insumoId, estado, busqueda, pageable));
    }

    @Operation(summary = "Desactivar una equivalencia (se conserva en el historial)")
    @PatchMapping("/equivalencias/{id}/desactivar")
    @PreAuthorize(CONCILIAR)
    public ResponseEntity<CfdiDtos.Equivalencia> desactivarEquivalencia(@PathVariable Long id) {
        return ResponseEntity.ok(equivalenciaService.desactivar(id));
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<Map<String, Object>> conflicto(DataIntegrityViolationException e) {
        log.warn("Conflicto de integridad en CFDI: {}", e.getMostSpecificCause().getMessage());
        return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of(
                "status", HttpStatus.CONFLICT.value(),
                "message", "Otro usuario modificó la misma información al mismo tiempo; recarga e inténtalo de nuevo"));
    }
}
