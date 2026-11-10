package com.mobilesco.mobilesco_back.modules.compra.infrastructure.in.api.dtos;

import java.time.LocalDate;

public record PrecioAnteriorCompraDTO(
        Long insumoId,
        String insumoNombre,
        Double precioUnitario,
        Double factorConversion,
        String unidadCompraSimbolo,
        LocalDate fechaCompra) {
}
