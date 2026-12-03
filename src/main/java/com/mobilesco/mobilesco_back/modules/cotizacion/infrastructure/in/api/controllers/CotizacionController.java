package com.mobilesco.mobilesco_back.modules.cotizacion.infrastructure.in.api.controllers;

import static org.springframework.data.core.TypedPropertyPath.path;

import java.time.LocalDate;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.List;

import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.data.domain.*;
import org.springframework.http.*;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import com.mobilesco.mobilesco_back.config.ApiPaths;
import com.mobilesco.mobilesco_back.modules.cotizacion.application.usecases.CotizacionService;
import com.mobilesco.mobilesco_back.modules.cotizacion.application.usecases.CotizacionWhatsAppService;
import com.mobilesco.mobilesco_back.modules.cotizacion.application.usecases.FleteService;
import com.mobilesco.mobilesco_back.modules.pedidoventa.application.usecases.PedidoVentaService;
import org.springframework.security.core.Authentication;
import com.mobilesco.mobilesco_back.modules.cotizacion.domain.models.CotizacionModel;
import com.mobilesco.mobilesco_back.modules.cotizacion.domain.models.EstadoCotizacion;
import com.mobilesco.mobilesco_back.modules.cotizacion.infrastructure.in.api.dtos.*;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping(ApiPaths.COTIZACIONES)
@RequiredArgsConstructor
@PreAuthorize("hasAuthority('VIEW_QUOTES')")
public class CotizacionController {
    private final CotizacionService cotizacionService;
    private final CotizacionWhatsAppService whatsAppService;
    private final FleteService fleteService;
    private final PedidoVentaService pedidoVentaService;

    @PostMapping("/flete/cotizar")
    @PreAuthorize("hasAuthority('VIEW_QUOTES') and (hasAuthority('ACTION_QUOTES_CREATE') or hasAuthority('ACTION_QUOTES_EDIT'))")
    public CotizacionFleteResponseDTO cotizarFlete(@Valid @RequestBody CotizacionFleteRequestDTO dto) {
        return fleteService.cotizar(dto);
    }

    @GetMapping("/flete/origen")
    public FleteOrigenDTO obtenerOrigenFlete() {
        return fleteService.obtenerOrigen();
    }

    @GetMapping("/flete/tabulador")
    public List<FleteTabuladorDTO> listarTabuladorFlete() {
        return fleteService.listarTabulador();
    }

    @PutMapping("/flete/tabulador")
    @PreAuthorize("hasAuthority('VIEW_QUOTES') and hasAuthority('ACTION_QUOTES_EDIT')")
    public List<FleteTabuladorDTO> guardarTabuladorFlete(@RequestBody List<FleteTabuladorDTO> filas) {
        return fleteService.guardarTabulador(filas);
    }

    @GetMapping
    public Page<CotizacionResponseDTO> listar(
            @RequestParam(required = false) EstadoCotizacion estado,
            @RequestParam(required = false) String busqueda,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate venceDesde,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate venceHasta,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size) {
        return cotizacionService.listar(estado, busqueda, desde, hasta, venceDesde, venceHasta,
                PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 100),
                        Sort.by(Sort.Direction.DESC, path(CotizacionModel::getFechaRegistro))));
    }

    @GetMapping(value = "/reporte/excel", produces = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")
    public ResponseEntity<byte[]> reporteExcel(
            @RequestParam(required = false) EstadoCotizacion estado,
            @RequestParam(required = false) String busqueda,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate venceDesde,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate venceHasta) throws IOException {
        try (var libro = new XSSFWorkbook(); var salida = new ByteArrayOutputStream()) {
            var hoja = libro.createSheet("Cotizaciones");
            String[] columnas = { "Folio", "Cliente", "Emisión", "Vencimiento", "Estado", "Total (MXN)" };
            var encabezado = hoja.createRow(0);
            for (int i = 0; i < columnas.length; i++) encabezado.createCell(i).setCellValue(columnas[i]);
            int fila = 1;
            for (int pagina = 0;; pagina++) {
                var resultados = cotizacionService.listar(estado, busqueda, desde, hasta, venceDesde, venceHasta,
                        PageRequest.of(pagina, 100, Sort.by(Sort.Direction.DESC, path(CotizacionModel::getFechaRegistro))));
                for (var cotizacion : resultados.getContent()) {
                    var row = hoja.createRow(fila++);
                    row.createCell(0).setCellValue(cotizacion.getFolio());
                    row.createCell(1).setCellValue(cotizacion.getClienteNombre());
                    row.createCell(2).setCellValue(String.valueOf(cotizacion.getFechaEmision()));
                    row.createCell(3).setCellValue(String.valueOf(cotizacion.getFechaVencimiento()));
                    row.createCell(4).setCellValue(cotizacion.getEstado().name());
                    row.createCell(5).setCellValue(cotizacion.getTotal().doubleValue());
                }
                if (!resultados.hasNext()) break;
            }
            for (int i = 0; i < columnas.length; i++) hoja.setColumnWidth(i, new int[] { 20, 36, 16, 16, 20, 18 }[i] * 256);
            hoja.createFreezePane(0, 1);
            libro.write(salida);
            return ResponseEntity.ok()
                    .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=cotizaciones.xlsx")
                    .body(salida.toByteArray());
        }
    }

    @GetMapping("/{id}")
    public CotizacionResponseDTO obtener(@PathVariable Long id) {
        return cotizacionService.obtener(id);
    }

    @GetMapping("/productos")
    public List<ProductoCotizableDTO> buscarProductos(
            @RequestParam(required = false) String busqueda,
            @RequestParam(defaultValue = "TODOS") String tipo) {
        return cotizacionService.buscarProductos(busqueda, tipo);
    }

    @GetMapping("/productos/{productoId}")
    public ProductoCotizableDTO obtenerProductoCotizable(@PathVariable Long productoId) {
        return cotizacionService.obtenerProductoCotizable(productoId);
    }

    @PostMapping
    public ResponseEntity<CotizacionResponseDTO> crear(@Valid @RequestBody CotizacionRequestDTO dto) {
        return ResponseEntity.status(HttpStatus.CREATED).body(cotizacionService.crear(dto));
    }

    @PutMapping("/{id}")
    public CotizacionResponseDTO actualizar(@PathVariable Long id, @Valid @RequestBody CotizacionRequestDTO dto) {
        return cotizacionService.actualizar(id, dto);
    }

    @PatchMapping("/{id}/estado")
    public CotizacionResponseDTO cambiarEstado(@PathVariable Long id, @RequestParam EstadoCotizacion estado,
            Authentication auth) {
        return pedidoVentaService.cambiarEstadoCotizacion(id, estado, auth.getName());
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasAuthority('ACTION_QUOTES_EDIT')")
    public void eliminar(@PathVariable Long id) {
        cotizacionService.eliminar(id);
    }

    @PatchMapping("/{id}/cliente")
    @PreAuthorize("hasAuthority('ACTION_SALES_ORDERS_CREATE')")
    public CotizacionResponseDTO asociarClienteParaPedido(@PathVariable Long id, @RequestParam Long clienteId) {
        return cotizacionService.asociarClienteParaPedido(id, clienteId);
    }

    @PostMapping(value = "/{id}/whatsapp", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public java.util.Map<String, String> enviarPorWhatsApp(@PathVariable Long id, @RequestPart("archivo") MultipartFile archivo) {
        return java.util.Map.of("messageId", whatsAppService.enviar(id, archivo));
    }
}
