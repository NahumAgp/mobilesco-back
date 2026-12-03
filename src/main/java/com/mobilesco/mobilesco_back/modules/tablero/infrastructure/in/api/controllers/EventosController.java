package com.mobilesco.mobilesco_back.modules.tablero.infrastructure.in.api.controllers;

import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import com.mobilesco.mobilesco_back.config.ApiPaths;
import com.mobilesco.mobilesco_back.modules.tablero.application.usecases.TableroEventosService;

import lombok.RequiredArgsConstructor;

/** Avisa a las pantallas abiertas que algo cambió. No envía datos: cada una consulta lo que puede ver. */
@RestController
@RequiredArgsConstructor
public class EventosController {
    private final TableroEventosService eventosService;

    @GetMapping(value = ApiPaths.EVENTOS, produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<SseEmitter> eventos() {
        // Sin esto nginx retiene los avisos hasta llenar su búfer.
        return ResponseEntity.ok().header("X-Accel-Buffering", "no").body(eventosService.conectar());
    }
}
