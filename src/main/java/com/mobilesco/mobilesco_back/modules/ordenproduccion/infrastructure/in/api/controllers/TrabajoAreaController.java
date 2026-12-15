package com.mobilesco.mobilesco_back.modules.ordenproduccion.infrastructure.in.api.controllers;

import java.util.List;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import com.mobilesco.mobilesco_back.config.ApiPaths;
import com.mobilesco.mobilesco_back.modules.areatrabajo.infrastructure.in.api.dtos.EmpleadoOpcionDTO;
import com.mobilesco.mobilesco_back.modules.ordenproduccion.application.usecases.TrabajoAreaService;
import com.mobilesco.mobilesco_back.modules.ordenproduccion.infrastructure.in.api.dtos.TrabajoAreaDTO;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController @RequiredArgsConstructor
@RequestMapping(ApiPaths.ORDENES_PRODUCCION+"/mi-area")
@PreAuthorize("hasAuthority('VIEW_AREA_WORK') or hasAuthority('VIEW_PRODUCTION_ORDERS')")
public class TrabajoAreaController {
    private final TrabajoAreaService service;
    @GetMapping public List<TrabajoAreaDTO> listar(Authentication auth){
        return service.listar(auth.getName(),todaLaPlanta(auth));
    }
    @GetMapping("/resumen") public TrabajoAreaDTO.Resumen resumen(Authentication auth){
        return service.resumen(auth.getName(),todaLaPlanta(auth));
    }
    @GetMapping("/trabajadores") public List<EmpleadoOpcionDTO> trabajadores(Authentication auth){
        return service.trabajadores(auth.getName(),todaLaPlanta(auth));
    }
    @PostMapping("/avances")
    @PreAuthorize("(hasAuthority('VIEW_AREA_WORK') and hasAuthority('ACTION_AREA_PROGRESS')) or (hasAuthority('VIEW_PRODUCTION_ORDERS') and hasAuthority('ACTION_PRODUCTION_PROGRESS'))")
    public List<TrabajoAreaDTO> registrar(@Valid @RequestBody TrabajoAreaDTO.Registro dto,Authentication auth){
        return service.registrar(dto,auth.getName(),todaLaPlanta(auth));
    }
    /** Supervisión y almacén ven toda la planta; cada jefe ve sólo su área. */
    private boolean todaLaPlanta(Authentication auth){
        return tiene(auth,"VIEW_PRODUCTION_ORDERS")
                && (tiene(auth,"ACTION_PRODUCTION_PROGRESS") || !tiene(auth,"VIEW_AREA_WORK"));
    }
    private boolean tiene(Authentication auth,String permiso){
        return auth.getAuthorities().stream().anyMatch(a->permiso.equals(a.getAuthority()));
    }
}
