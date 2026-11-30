package com.mobilesco.mobilesco_back.modules.rh.infrastructure.in.api.controllers;

import java.util.List;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import com.mobilesco.mobilesco_back.modules.rh.application.usecases.ReclutamientoService;
import com.mobilesco.mobilesco_back.modules.rh.infrastructure.in.api.dtos.RhRequests;
import com.mobilesco.mobilesco_back.modules.rh.infrastructure.in.api.dtos.RhResponses;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import lombok.RequiredArgsConstructor;

/** Vacantes y candidaturas. */
@RestController
@RequestMapping("/api/v1/rh")
@PreAuthorize("hasAuthority('VIEW_HR')")
@RequiredArgsConstructor
public class RhReclutamientoController {
    private static final String GESTION = "hasAuthority('VIEW_HR') and hasAuthority('ACTION_HR_MANAGE')";

    private final ReclutamientoService reclutamiento;

    public record CambioEtapa(@NotBlank String etapa) {}

    @GetMapping("/vacantes")
    public List<RhResponses.Vacante> vacantes() {
        return reclutamiento.vacantes().stream().map(RhResponses.Vacante::de).toList();
    }

    @PostMapping("/vacantes")
    @PreAuthorize(GESTION)
    public RhResponses.Vacante crearVacante(@Valid @RequestBody RhRequests.Vacante dto) {
        return RhResponses.Vacante.de(reclutamiento.crearVacante(dto));
    }

    @PostMapping("/vacantes/{id}/cerrar")
    @PreAuthorize(GESTION)
    public RhResponses.Vacante cerrarVacante(@PathVariable Long id) {
        return RhResponses.Vacante.de(reclutamiento.cerrarVacante(id));
    }

    @GetMapping("/vacantes/{id}/candidaturas")
    public List<RhResponses.Candidatura> candidaturas(@PathVariable Long id) {
        return reclutamiento.candidaturas(id).stream().map(RhResponses.Candidatura::de).toList();
    }

    @PostMapping("/vacantes/{id}/candidaturas")
    @PreAuthorize(GESTION)
    public RhResponses.Candidatura postular(@PathVariable Long id, @Valid @RequestBody RhRequests.Candidatura dto) {
        return RhResponses.Candidatura.de(reclutamiento.postular(id, dto));
    }

    @PostMapping("/candidaturas/{id}/etapa")
    @PreAuthorize(GESTION)
    public RhResponses.Candidatura mover(@PathVariable Long id, @Valid @RequestBody CambioEtapa dto) {
        return RhResponses.Candidatura.de(reclutamiento.moverCandidatura(id, dto.etapa()));
    }
}
