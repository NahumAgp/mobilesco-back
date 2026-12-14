package com.mobilesco.mobilesco_back.modules.pedidoventa.infrastructure.in.api.controllers;

import java.util.List;

import org.springframework.http.*;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import com.mobilesco.mobilesco_back.config.ApiPaths;
import com.mobilesco.mobilesco_back.modules.pedidoventa.application.usecases.FolioHojaVentaService;
import com.mobilesco.mobilesco_back.modules.pedidoventa.application.usecases.FormatoMembretadoService;
import com.mobilesco.mobilesco_back.modules.pedidoventa.domain.models.TipoHojaVenta;
import com.mobilesco.mobilesco_back.modules.pedidoventa.infrastructure.in.api.dtos.VentaDTO.*;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/** Configuración de los formatos membretados: folio que sigue, acomodo de campos y escaneo de la hoja. */
@RestController @RequestMapping(ApiPaths.PEDIDOS_VENTA + "/formatos") @RequiredArgsConstructor
@PreAuthorize("hasAuthority('VIEW_SALES_ORDERS')")
public class FormatoMembretadoController {
    private static final String EDITAR = "hasAuthority('VIEW_SALES_ORDERS') and hasAuthority('ACTION_SALES_ORDERS_EDIT')";
    private final FormatoMembretadoService service;
    private final FolioHojaVentaService folioService;

    @GetMapping
    public List<FormatoMembretado> listar() { return service.listar(); }

    @PutMapping("/{tipo}/folio")
    @PreAuthorize(EDITAR)
    public FolioFormato ajustarFolio(@PathVariable TipoHojaVenta tipo, @Valid @RequestBody FolioFormato nuevo, Authentication auth) {
        return new FolioFormato(folioService.ajustar(tipo, nuevo.folio(), auth.getName()));
    }

    @PutMapping("/{tipo}/diseno")
    @PreAuthorize(EDITAR)
    public ResponseEntity<Void> guardarDiseno(@PathVariable TipoHojaVenta tipo, @Valid @RequestBody DisenoFormato nuevo, Authentication auth) {
        service.guardarDiseno(tipo, nuevo.diseno(), auth.getName());
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/{tipo}/fondo")
    public ResponseEntity<byte[]> fondo(@PathVariable TipoHojaVenta tipo) {
        var fondo = service.fondo(tipo);
        return ResponseEntity.ok().contentType(MediaType.parseMediaType(fondo.getTipoContenido()))
                .cacheControl(CacheControl.noStore()).header("X-Content-Type-Options", "nosniff").body(fondo.getContenido());
    }

    @PutMapping(value = "/{tipo}/fondo", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize(EDITAR)
    public ResponseEntity<Void> guardarFondo(@PathVariable TipoHojaVenta tipo, @RequestParam("archivo") MultipartFile archivo, Authentication auth) {
        service.guardarFondo(tipo, archivo, auth.getName());
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/{tipo}/fondo")
    @PreAuthorize(EDITAR)
    public ResponseEntity<Void> quitarFondo(@PathVariable TipoHojaVenta tipo) {
        service.quitarFondo(tipo);
        return ResponseEntity.noContent().build();
    }
}
