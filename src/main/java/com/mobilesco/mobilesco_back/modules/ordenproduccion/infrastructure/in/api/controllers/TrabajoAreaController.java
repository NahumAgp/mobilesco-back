package com.mobilesco.mobilesco_back.modules.ordenproduccion.infrastructure.in.api.controllers;

import java.util.List;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import com.mobilesco.mobilesco_back.config.ApiPaths;
import com.mobilesco.mobilesco_back.modules.ordenproduccion.application.usecases.TrabajoAreaService;
import com.mobilesco.mobilesco_back.modules.ordenproduccion.infrastructure.in.api.dtos.TrabajoAreaDTO;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController @RequiredArgsConstructor
@RequestMapping(ApiPaths.ORDENES_PRODUCCION+"/mi-area")
@PreAuthorize("hasAuthority('VIEW_AREA_WORK')")
public class TrabajoAreaController {
    private final TrabajoAreaService service;
    @GetMapping public List<TrabajoAreaDTO> listar(Authentication auth){return service.listar(auth.getName());}
    @PostMapping("/{ordenId}/operaciones/{operacionId}/avances")
    @PreAuthorize("hasAuthority('VIEW_AREA_WORK') and hasAuthority('ACTION_AREA_PROGRESS')")
    public TrabajoAreaDTO registrar(@PathVariable Long ordenId,@PathVariable Long operacionId,
            @Valid @RequestBody TrabajoAreaDTO.AvanceSolicitud dto,Authentication auth){
        return service.registrar(ordenId,operacionId,dto,auth.getName());
    }
}
