package com.mobilesco.mobilesco_back.modules.rh.infrastructure.in.api.controllers;

import java.util.List;

import org.springframework.data.domain.Page;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import com.mobilesco.mobilesco_back.modules.rh.application.usecases.AsistenciaService;
import com.mobilesco.mobilesco_back.modules.rh.application.usecases.AusenciaService;
import com.mobilesco.mobilesco_back.modules.rh.application.usecases.CatalogoAusenciaService;
import com.mobilesco.mobilesco_back.modules.rh.application.usecases.MiRhService;
import com.mobilesco.mobilesco_back.modules.rh.infrastructure.in.api.dtos.RhRequests;
import com.mobilesco.mobilesco_back.modules.rh.infrastructure.in.api.dtos.RhResponses;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/** Mi RH: cualquier cuenta autenticada y vinculada a un empleado, sólo sobre sí misma. */
@RestController
@RequestMapping("/api/v1/rh/me")
@PreAuthorize("isAuthenticated()")
@RequiredArgsConstructor
public class RhAutogestionController {
    private final MiRhService miRh;
    private final AusenciaService ausencias;
    private final CatalogoAusenciaService catalogo;
    private final AsistenciaService asistencias;

    @GetMapping
    public RhResponses.MiRh miRh(Authentication auth) {
        return miRh.miRh(auth.getName());
    }

    @GetMapping("/asistencias")
    public Page<RhResponses.Asistencia> misAsistencias(Authentication auth,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = RhPaginacion.TAMANO_POR_DEFECTO) int size) {
        return miRh.misAsistencias(auth.getName(), RhPaginacion.de(page, size)).map(RhResponses.Asistencia::de);
    }

    @GetMapping("/tipos-ausencia")
    public List<RhResponses.TipoAusencia> misTipos() {
        return catalogo.tiposActivos().stream().map(RhResponses.TipoAusencia::de).toList();
    }

    @PostMapping("/ausencias")
    public RhResponses.Ausencia solicitar(@Valid @RequestBody RhRequests.Ausencia dto, Authentication auth) {
        Long empleadoId = miRh.miEmpleado(auth.getName()).getId();
        return RhResponses.Ausencia.de(ausencias.solicitar(empleadoId, dto, auth.getName()));
    }

    @PostMapping("/ausencias/{id}/cancelar")
    public RhResponses.Ausencia cancelarPropia(@PathVariable Long id, Authentication auth) {
        return RhResponses.Ausencia.de(ausencias.cancelar(id, auth.getName(), false));
    }

    @PostMapping("/asistencia/entrada")
    public RhResponses.Asistencia entrada(Authentication auth) {
        return RhResponses.Asistencia.de(asistencias.marcarEntrada(auth.getName()));
    }

    @PostMapping("/asistencia/salida")
    public RhResponses.Asistencia salida(Authentication auth) {
        return RhResponses.Asistencia.de(asistencias.marcarSalida(auth.getName()));
    }
}
