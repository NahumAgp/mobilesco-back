package com.mobilesco.mobilesco_back.modules.kardex.infrastructure.in.api.dtos;

import java.time.LocalDateTime;

public record PrecioHistoricoInsumoDTO(
        LocalDateTime fecha,
        Double precio,
        String origen,
        String referencia) {
}
