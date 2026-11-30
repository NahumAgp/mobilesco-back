package com.mobilesco.mobilesco_back.modules.rh.infrastructure.in.api.controllers;

import java.util.List;

import org.springframework.data.domain.Page;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import com.mobilesco.mobilesco_back.modules.rh.application.usecases.AusenciaService;
import com.mobilesco.mobilesco_back.modules.rh.application.usecases.CatalogoAusenciaService;
import com.mobilesco.mobilesco_back.modules.rh.application.usecases.SaldoService;
import com.mobilesco.mobilesco_back.modules.rh.infrastructure.in.api.dtos.RhRequests;
import com.mobilesco.mobilesco_back.modules.rh.infrastructure.in.api.dtos.RhResponses;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/** Tipos de ausencia, feriados, asignaciones de días, saldos y solicitudes. */
@RestController
@RequestMapping("/api/v1/rh")
@PreAuthorize("hasAuthority('VIEW_HR')")
@RequiredArgsConstructor
public class RhAusenciaController {
    private static final String GESTION = "hasAuthority('VIEW_HR') and hasAuthority('ACTION_HR_MANAGE')";
    private static final String APROBACION = "hasAuthority('VIEW_HR') and hasAuthority('ACTION_HR_APPROVE')";

    private final CatalogoAusenciaService catalogo;
    private final SaldoService saldos;
    private final AusenciaService ausencias;

    @GetMapping("/tipos-ausencia")
    public List<RhResponses.TipoAusencia> tipos() {
        return catalogo.tipos().stream().map(RhResponses.TipoAusencia::de).toList();
    }

    @PostMapping("/tipos-ausencia")
    @PreAuthorize(GESTION)
    public RhResponses.TipoAusencia crearTipo(@Valid @RequestBody RhRequests.TipoAusencia dto) {
        return RhResponses.TipoAusencia.de(catalogo.crearTipo(dto));
    }

    @PutMapping("/tipos-ausencia/{id}")
    @PreAuthorize(GESTION)
    public RhResponses.TipoAusencia actualizarTipo(@PathVariable Long id, @Valid @RequestBody RhRequests.TipoAusencia dto) {
        return RhResponses.TipoAusencia.de(catalogo.actualizarTipo(id, dto));
    }

    @GetMapping("/feriados")
    public List<RhResponses.Feriado> feriados() {
        return catalogo.feriados().stream().map(RhResponses.Feriado::de).toList();
    }

    @PostMapping("/feriados")
    @PreAuthorize(GESTION)
    public RhResponses.Feriado crearFeriado(@Valid @RequestBody RhRequests.Feriado dto) {
        return RhResponses.Feriado.de(catalogo.crearFeriado(dto));
    }

    @GetMapping("/empleados/{id}/saldos")
    public List<RhResponses.Saldo> saldos(@PathVariable Long id, @RequestParam int ejercicio) {
        return saldos.saldos(id, ejercicio);
    }

    @GetMapping("/empleados/{id}/asignaciones")
    public List<RhResponses.Asignacion> asignaciones(@PathVariable Long id) {
        return saldos.asignaciones(id).stream().map(RhResponses.Asignacion::de).toList();
    }

    @PostMapping("/asignaciones")
    @PreAuthorize(GESTION)
    public RhResponses.Asignacion asignar(@Valid @RequestBody RhRequests.Asignacion dto, Authentication auth) {
        return RhResponses.Asignacion.de(saldos.asignar(dto, auth.getName()));
    }

    @GetMapping("/ausencias/pendientes")
    public List<RhResponses.Ausencia> pendientes() {
        return ausencias.pendientes().stream().map(RhResponses.Ausencia::de).toList();
    }

    @GetMapping("/empleados/{id}/ausencias")
    public Page<RhResponses.Ausencia> ausencias(@PathVariable Long id,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = RhPaginacion.TAMANO_POR_DEFECTO) int size) {
        return ausencias.ausencias(id, RhPaginacion.de(page, size)).map(RhResponses.Ausencia::de);
    }

    @PostMapping("/empleados/{id}/ausencias")
    @PreAuthorize(GESTION)
    public RhResponses.Ausencia registrar(@PathVariable Long id, @Valid @RequestBody RhRequests.Ausencia dto, Authentication auth) {
        return RhResponses.Ausencia.de(ausencias.solicitar(id, dto, auth.getName()));
    }

    @PostMapping("/ausencias/{id}/resolver")
    @PreAuthorize(APROBACION)
    public RhResponses.Ausencia resolver(@PathVariable Long id, @Valid @RequestBody RhRequests.Decision dto, Authentication auth) {
        return RhResponses.Ausencia.de(ausencias.resolver(id, dto, auth.getName()));
    }

    @PostMapping("/ausencias/{id}/cancelar")
    @PreAuthorize(APROBACION)
    public RhResponses.Ausencia cancelar(@PathVariable Long id, Authentication auth) {
        return RhResponses.Ausencia.de(ausencias.cancelar(id, auth.getName(), true));
    }
}
