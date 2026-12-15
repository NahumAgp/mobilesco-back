package com.mobilesco.mobilesco_back.modules.producto.infrastructure.in.api.dtos;

import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Un complemento elegido para un producto: modelo de complemento (que trae su tipo) y color. */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class ComplementoElegidoDTO {
    @NotNull(message = "Falta el modelo del complemento")
    private Long complementoId;
    @NotNull(message = "Falta el color del complemento")
    private Long colorId;
}
