package com.mobilesco.mobilesco_back.modules.compra.infrastructure.in.api.dtos;

import java.time.LocalDate;

public record CompraReporteFilaDTO(
        Long id,
        String folio,
        LocalDate fechaCompra,
        String proveedorRazonSocial,
        String metodoPago,
        Double total,
        String estado) {
}
