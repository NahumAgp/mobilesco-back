package com.mobilesco.mobilesco_back.modules.complemento.infrastructure.in.api.dtos;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ComplementoTipoResponseDTO {
    private Long id;
    private String codigo;
    private String nombre;
    private Integer orden;
    private Boolean activo;
    private long modelos;
    private long productos;
}
