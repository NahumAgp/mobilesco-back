package com.mobilesco.mobilesco_back.modules.almacen.infrastructure.in.api.dtos;

/** Insumo con su lugar en el almacen, tal como se capturo; el mapa agrupa por anaquel, fila y columna. */
public record InsumoUbicadoDTO(
        Long id,
        String codigo,
        String nombre,
        String ubicacion,
        String fila,
        String columna,
        Double disponible,
        Double stockMinimo,
        String unidad) {
}
