package com.mobilesco.mobilesco_back.modules.modelo.infrastructure.in.api.dtos;

import java.util.List;

/**
 * Modelo activo para buscarlo al agregarle productos: por código, nombre, clasificación o el SKU de
 * cualquiera de sus productos, con una foto para reconocerlo.
 */
public record ModeloBuscadorDTO(Long id, String codigo, String nombre, String lineaNombre, String familiaNombre,
        String subfamiliaNombre, String urlImagen, List<String> skus) {}
