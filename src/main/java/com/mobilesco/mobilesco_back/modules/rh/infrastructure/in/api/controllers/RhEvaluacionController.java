package com.mobilesco.mobilesco_back.modules.rh.infrastructure.in.api.controllers;

import java.util.List;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import com.mobilesco.mobilesco_back.modules.rh.application.usecases.EvaluacionService;
import com.mobilesco.mobilesco_back.modules.rh.infrastructure.in.api.dtos.RhRequests;
import com.mobilesco.mobilesco_back.modules.rh.infrastructure.in.api.dtos.RhResponses;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/** Evaluaciones de desempeño. */
@RestController
@RequestMapping("/api/v1/rh")
@PreAuthorize("hasAuthority('VIEW_HR')")
@RequiredArgsConstructor
public class RhEvaluacionController {
    private static final String GESTION = "hasAuthority('VIEW_HR') and hasAuthority('ACTION_HR_MANAGE')";

    private final EvaluacionService evaluaciones;

    @GetMapping("/empleados/{id}/evaluaciones")
    public List<RhResponses.Evaluacion> evaluaciones(@PathVariable Long id) {
        return evaluaciones.evaluaciones(id).stream().map(RhResponses.Evaluacion::de).toList();
    }

    @PostMapping("/evaluaciones")
    @PreAuthorize(GESTION)
    public RhResponses.Evaluacion crear(@Valid @RequestBody RhRequests.Evaluacion dto, Authentication auth) {
        return RhResponses.Evaluacion.de(evaluaciones.crear(dto, auth.getName()));
    }

    @PutMapping("/evaluaciones/{id}")
    @PreAuthorize(GESTION)
    public RhResponses.Evaluacion actualizar(@PathVariable Long id, @Valid @RequestBody RhRequests.Evaluacion dto) {
        return RhResponses.Evaluacion.de(evaluaciones.actualizar(id, dto));
    }

    @PostMapping("/evaluaciones/{id}/finalizar")
    @PreAuthorize(GESTION)
    public RhResponses.Evaluacion finalizar(@PathVariable Long id) {
        return RhResponses.Evaluacion.de(evaluaciones.finalizar(id));
    }
}
