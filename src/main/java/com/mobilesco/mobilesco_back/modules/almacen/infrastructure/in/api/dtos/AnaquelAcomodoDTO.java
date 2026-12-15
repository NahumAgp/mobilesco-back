package com.mobilesco.mobilesco_back.modules.almacen.infrastructure.in.api.dtos;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Anaquel y la pared o pasillo donde esta; el orden es el de la lista. Sin zona es un anaquel sin acomodar. */
public record AnaquelAcomodoDTO(
        @NotBlank(message = "Falta el nombre del anaquel") @Size(max = 255) String anaquel,
        @Size(max = 60, message = "El nombre de la pared admite hasta 60 caracteres") String zona) {
}
