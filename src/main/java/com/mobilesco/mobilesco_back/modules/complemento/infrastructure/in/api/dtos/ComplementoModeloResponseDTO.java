package com.mobilesco.mobilesco_back.modules.complemento.infrastructure.in.api.dtos;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ComplementoModeloResponseDTO {
    private Long id;
    private Long tipoId;
    private String tipoNombre;
    private String tipoCodigo;
    private String codigo;
    private String nombre;
    private String descripcion;
    private Boolean activo;
    private long productos;
}
