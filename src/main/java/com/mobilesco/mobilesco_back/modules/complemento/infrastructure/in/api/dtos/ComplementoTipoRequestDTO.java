package com.mobilesco.mobilesco_back.modules.complemento.infrastructure.in.api.dtos;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class ComplementoTipoRequestDTO {
    @Size(max = 10, message = "El código no puede exceder 10 caracteres")
    @Pattern(regexp = "^[A-Za-z0-9]*$", message = "El código sólo puede tener letras y números")
    private String codigo;

    @NotBlank(message = "El nombre es obligatorio")
    @Size(max = 60, message = "El nombre no puede exceder 60 caracteres")
    private String nombre;

    private Integer orden;
}
