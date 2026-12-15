package com.mobilesco.mobilesco_back.modules.complemento.infrastructure.in.api.dtos;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class ComplementoModeloRequestDTO {
    private Long tipoId;

    /** Opcional al crear: si no viene, se arma con el nombre. */
    @Size(max = 10, message = "El código no puede exceder 10 caracteres")
    @Pattern(regexp = "^[A-Za-z0-9]*$", message = "El código sólo puede tener letras y números")
    private String codigo;

    @NotBlank(message = "El nombre es obligatorio")
    @Size(max = 100, message = "El nombre no puede exceder 100 caracteres")
    private String nombre;

    @Size(max = 255, message = "La descripción no puede exceder 255 caracteres")
    private String descripcion;
}
