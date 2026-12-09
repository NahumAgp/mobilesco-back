package com.mobilesco.mobilesco_back.modules.cotizacion.infrastructure.in.api.dtos;

import java.math.BigDecimal;
import java.util.List;
import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class ProductoCotizableDTO {
    private Long id;
    private String sku;
    private String nombre;
    private String modelo;
    private String linea;
    private String familia;
    private String imagenPrincipalUrl;
    private boolean cotizable;
    private BigDecimal costoTotal;
    private List<String> faltantes;
    /** Avisos que no impiden cotizar, como insumos sin compra reciente. */
    private List<String> avisos;
}
