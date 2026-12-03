package com.mobilesco.mobilesco_back.modules.pedidoventa.infrastructure.in.api.controllers;

import java.time.LocalDate;

import org.springframework.http.*;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import com.mobilesco.mobilesco_back.config.ApiPaths;
import com.mobilesco.mobilesco_back.modules.pedidoventa.application.usecases.VentaService;
import com.mobilesco.mobilesco_back.modules.pedidoventa.infrastructure.in.api.dtos.VentaDTO.*;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController @RequestMapping(ApiPaths.CUENTAS_POR_COBRAR) @RequiredArgsConstructor
@PreAuthorize("hasAuthority('VIEW_ACCOUNTS_RECEIVABLE')")
public class CuentaPorCobrarController {
    private static final String EDITAR = "hasAuthority('VIEW_ACCOUNTS_RECEIVABLE') and hasAuthority('ACTION_ACCOUNTS_RECEIVABLE_EDIT')";
    private final VentaService service;

    @GetMapping("/resumen")
    public Resumen resumen(@RequestParam(required = false) LocalDate desde, @RequestParam(required = false) LocalDate hasta) {
        return service.resumen(desde, hasta);
    }

    @GetMapping("/{pedidoId}")
    public Cuenta cuenta(@PathVariable Long pedidoId) { return service.cuenta(pedidoId); }

    @PostMapping("/{pedidoId}/pagos") @PreAuthorize(EDITAR)
    public ResponseEntity<Cuenta> pagar(@PathVariable Long pedidoId, @Valid @RequestBody NuevoPago dto, Authentication auth) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.registrarPago(pedidoId, dto, auth.getName()));
    }

    @PatchMapping("/{pedidoId}/pagos/{pagoId}/anular") @PreAuthorize(EDITAR)
    public Cuenta anular(@PathVariable Long pedidoId, @PathVariable Long pagoId, @Valid @RequestBody Anulacion dto, Authentication auth) {
        return service.anularPago(pedidoId, pagoId, dto.motivo(), auth.getName());
    }

    @PatchMapping("/{pedidoId}/fecha-limite") @PreAuthorize(EDITAR)
    public Cuenta fechaLimite(@PathVariable Long pedidoId, @RequestBody FechaLimite dto, Authentication auth) {
        return service.cambiarFechaLimite(pedidoId, dto.fechaLimitePago(), auth.getName());
    }
}
