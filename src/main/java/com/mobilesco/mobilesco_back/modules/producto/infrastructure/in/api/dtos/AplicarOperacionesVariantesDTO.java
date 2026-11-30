package com.mobilesco.mobilesco_back.modules.producto.infrastructure.in.api.dtos;

import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Copia cantidades y orden de operaciones de una variante a otras variantes elegidas del mismo modelo.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AplicarOperacionesVariantesDTO {

    @NotEmpty(message = "Elige al menos una variante destino")
    private List<Long> productosDestinoIds;

    @NotEmpty(message = "Elige al menos una operación")
    private List<@Valid ProductoOperacionCreateDTO> operaciones;

    /** Si es true, agrega a la variante destino las operaciones que no tenga. */
    private boolean agregarFaltantes;
}
