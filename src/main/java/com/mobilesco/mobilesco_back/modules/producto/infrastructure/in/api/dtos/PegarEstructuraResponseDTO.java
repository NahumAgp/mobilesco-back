package com.mobilesco.mobilesco_back.modules.producto.infrastructure.in.api.dtos;

import lombok.Builder;
import lombok.Data;

/** Resultado de pegar insumos u operaciones copiados en la hoja de costos de un producto. */
@Data
@Builder
public class PegarEstructuraResponseDTO {
    private Integer renglonesActualizados;
    private Integer renglonesAgregados;
    private Integer renglonesQuitados;
}
