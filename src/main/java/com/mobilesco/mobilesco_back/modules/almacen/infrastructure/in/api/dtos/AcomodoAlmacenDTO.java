package com.mobilesco.mobilesco_back.modules.almacen.infrastructure.in.api.dtos;

import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record AcomodoAlmacenDTO(
        @NotNull(message = "Falta la lista de anaqueles")
        @Size(max = 500, message = "El acomodo admite hasta 500 anaqueles")
        List<@Valid @NotNull AnaquelAcomodoDTO> anaqueles) {
}
