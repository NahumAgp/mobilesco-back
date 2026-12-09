package com.mobilesco.mobilesco_back.modules.producto.infrastructure.in.api.dtos;

import java.math.BigDecimal;
import java.util.List;

import lombok.Builder;
import lombok.Data;

/** Qué le falta a cada variante de un modelo para quedar lista para cotizar. */
@Data
@Builder
public class ModeloAvanceDTO {
    private Long modeloId;
    private String modeloNombre;
    /** Variantes activas. */
    private int totalVariantes;
    private int listasParaCotizar;
    private int sinImagen;
    private List<VarianteAvanceDTO> variantes;

    @Data
    @Builder
    public static class VarianteAvanceDTO {
        private Long productoId;
        private String sku;
        private String nombre;
        private String categoria;
        private String material;
        private String color;
        private boolean activo;
        private boolean tieneImagen;
        private boolean cotizable;
        private BigDecimal costoTotal;
        private List<String> faltantes;
    }
}
