package com.mobilesco.mobilesco_back.modules.producto.infrastructure.in.api.dtos;

import java.util.List;

import lombok.Builder;
import lombok.Data;

/** Resultado de copiar renglones de estructura (insumos u operaciones) a otras variantes. */
@Data
@Builder
public class AplicacionVariantesResponseDTO {
    private Integer productosActualizados;
    private Integer renglonesActualizados;
    private Integer renglonesAgregados;
    /** Renglones que no se copiaron porque la variante destino no los tiene y no se pidio agregarlos. */
    private Integer renglonesOmitidos;
    private List<String> productosSku;
}
