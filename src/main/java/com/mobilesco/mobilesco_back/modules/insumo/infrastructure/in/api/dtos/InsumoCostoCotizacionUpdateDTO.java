package com.mobilesco.mobilesco_back.modules.insumo.infrastructure.in.api.dtos;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.Data;

/** Precio capturado como ultima compra del insumo, en su unidad de consumo. */
@Data
public class InsumoCostoCotizacionUpdateDTO {

    @NotNull(message = "El costo es obligatorio")
    @Positive(message = "El costo debe ser mayor a 0")
    private Double costoCotizacion;
}
