package com.mobilesco.mobilesco_back.modules.almacen.infrastructure.in.api.dtos;

import java.time.LocalDate;

import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class AlmacenResponseDTO {

    private Long id;
    private String nombre;
    private String descripcion;
    private Boolean activo;
    private LocalDate fechaRegistro;
    private long totalInsumos;
    private long insumosActivos;
    private long insumosStockBajo;
}
