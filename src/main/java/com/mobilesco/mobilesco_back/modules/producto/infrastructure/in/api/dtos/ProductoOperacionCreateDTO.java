package com.mobilesco.mobilesco_back.modules.producto.infrastructure.in.api.dtos;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProductoOperacionCreateDTO {
    
    @NotNull(message = "El ID de la operación es requerido")
    private Long operacionId;
    
    @NotNull(message = "La cantidad es requerida")
    @Min(value = 1, message = "La cantidad mínima es 1")
    private Integer cantidad;
    
    private String observaciones;

    @Size(max = 10000)
    private String instruccionesTecnicas;
    @Size(max = 10000)
    private String indicacionesCorte;
    @Size(max = 10000)
    private String indicacionesDoblez;
    @Size(max = 10000)
    private String criteriosCalidad;
    
    private Integer orden;
}
