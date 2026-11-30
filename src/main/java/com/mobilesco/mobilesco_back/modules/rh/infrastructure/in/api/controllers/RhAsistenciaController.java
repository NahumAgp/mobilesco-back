package com.mobilesco.mobilesco_back.modules.rh.infrastructure.in.api.controllers;

import java.time.LocalDateTime;

import org.springframework.data.domain.Page;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import com.mobilesco.mobilesco_back.modules.rh.application.usecases.AsistenciaService;
import com.mobilesco.mobilesco_back.modules.rh.infrastructure.in.api.dtos.RhResponses;

import lombok.RequiredArgsConstructor;

/** Consulta y corrección de asistencia por RH. */
@RestController
@RequestMapping("/api/v1/rh")
@PreAuthorize("hasAuthority('VIEW_HR')")
@RequiredArgsConstructor
public class RhAsistenciaController {
    private final AsistenciaService asistencias;

    public record CorreccionAsistencia(LocalDateTime entrada, LocalDateTime salida, String nota) {}

    @GetMapping("/empleados/{id}/asistencias")
    public Page<RhResponses.Asistencia> asistencias(@PathVariable Long id,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = RhPaginacion.TAMANO_POR_DEFECTO) int size) {
        return asistencias.asistencias(id, RhPaginacion.de(page, size)).map(RhResponses.Asistencia::de);
    }

    @PutMapping("/asistencias/{id}")
    @PreAuthorize("hasAuthority('VIEW_HR') and hasAuthority('ACTION_HR_MANAGE')")
    public RhResponses.Asistencia corregir(@PathVariable Long id, @RequestBody CorreccionAsistencia dto, Authentication auth) {
        return RhResponses.Asistencia.de(asistencias.corregir(id, dto.entrada(), dto.salida(), dto.nota(), auth.getName()));
    }
}
