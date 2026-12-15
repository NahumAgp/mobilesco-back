package com.mobilesco.mobilesco_back.modules.almacen.infrastructure.in.api.dtos;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class AlmacenRequestDTO {

    @NotBlank(message = "El nombre del almacén es obligatorio")
    @Size(max = 120, message = "El nombre debe tener máximo 120 caracteres")
    private String nombre;

    @Size(max = 255, message = "La descripción debe tener máximo 255 caracteres")
    private String descripcion;
}
