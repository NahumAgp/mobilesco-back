package com.mobilesco.mobilesco_back.modules.producto.infrastructure.in.api.dtos;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProductoComplementoResponseDTO {
    private Long tipoId;
    private String tipoNombre;
    private Long complementoId;
    private String complementoCodigo;
    private String complementoNombre;
    private Long colorId;
    private String colorCodigo;
    private String colorNombre;
    private String colorHex;
    private String colorImagen;
}
