package com.mobilesco.mobilesco_back.modules.rh.infrastructure.in.api.controllers;

import java.time.LocalDate;
import java.util.List;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import com.mobilesco.mobilesco_back.modules.rh.application.usecases.ContratoService;
import com.mobilesco.mobilesco_back.modules.rh.application.usecases.ExpedienteService;
import com.mobilesco.mobilesco_back.modules.rh.application.usecases.RhResumenService;
import com.mobilesco.mobilesco_back.modules.rh.infrastructure.in.api.dtos.RhRequests;
import com.mobilesco.mobilesco_back.modules.rh.infrastructure.in.api.dtos.RhResponses;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/** Tablero, directorio, expedientes laborales y contratos. */
@RestController
@RequestMapping("/api/v1/rh")
@PreAuthorize("hasAuthority('VIEW_HR')")
@RequiredArgsConstructor
public class RhEquipoController {
    private static final String GESTION = "hasAuthority('VIEW_HR') and hasAuthority('ACTION_HR_MANAGE')";

    private final RhResumenService resumen;
    private final ExpedienteService expedientes;
    private final ContratoService contratos;

    @GetMapping("/resumen")
    public RhResponses.Resumen resumen() {
        return resumen.resumen();
    }

    @GetMapping("/equipo")
    public List<RhResponses.MiembroEquipo> equipo() {
        return expedientes.equipo().stream().map(RhResponses.MiembroEquipo::de).toList();
    }

    @GetMapping("/expedientes")
    public List<RhResponses.Expediente> expedientes() {
        return expedientes.expedientes().stream().map(RhResponses.Expediente::de).toList();
    }

    @GetMapping("/empleados/{id}/expediente")
    public RhResponses.Expediente expediente(@PathVariable Long id) {
        return RhResponses.Expediente.de(expedientes.expediente(id));
    }

    @PutMapping("/empleados/{id}/expediente")
    @PreAuthorize(GESTION)
    public RhResponses.Expediente guardarExpediente(@PathVariable Long id, @Valid @RequestBody RhRequests.Expediente dto) {
        return RhResponses.Expediente.de(expedientes.guardar(id, dto));
    }

    @GetMapping("/empleados/{id}/contratos")
    public List<RhResponses.Contrato> contratos(@PathVariable Long id) {
        return contratos.contratos(id).stream().map(RhResponses.Contrato::de).toList();
    }

    @PostMapping("/contratos")
    @PreAuthorize(GESTION)
    public RhResponses.Contrato crearContrato(@Valid @RequestBody RhRequests.Contrato dto) {
        return RhResponses.Contrato.de(contratos.crear(dto));
    }

    @PutMapping("/contratos/{id}")
    @PreAuthorize(GESTION)
    public RhResponses.Contrato actualizarContrato(@PathVariable Long id, @Valid @RequestBody RhRequests.Contrato dto) {
        return RhResponses.Contrato.de(contratos.actualizar(id, dto));
    }

    @PostMapping("/contratos/{id}/activar")
    @PreAuthorize(GESTION)
    public RhResponses.Contrato activarContrato(@PathVariable Long id) {
        return RhResponses.Contrato.de(contratos.activar(id));
    }

    @PostMapping("/contratos/{id}/finalizar")
    @PreAuthorize(GESTION)
    public RhResponses.Contrato finalizarContrato(@PathVariable Long id, @RequestParam LocalDate fechaFin) {
        return RhResponses.Contrato.de(contratos.finalizar(id, fechaFin));
    }
}
