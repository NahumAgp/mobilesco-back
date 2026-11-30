package com.mobilesco.mobilesco_back.modules.rh.infrastructure.in.api.controllers;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

/** Límites de paginación para los historiales de RH. El orden lo define cada consulta. */
final class RhPaginacion {
    static final String TAMANO_POR_DEFECTO = "50";
    private static final int TAMANO_MAXIMO = 200;

    private RhPaginacion() {}

    static Pageable de(int page, int size) {
        return PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), TAMANO_MAXIMO));
    }
}
