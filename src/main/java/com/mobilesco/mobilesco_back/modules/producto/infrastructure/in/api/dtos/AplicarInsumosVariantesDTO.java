package com.mobilesco.mobilesco_back.modules.producto.infrastructure.in.api.dtos;

import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Copia cantidades de insumos de una variante a otras variantes elegidas del mismo modelo.
 * Por defecto solo actualiza los insumos que la variante destino ya tiene; asi un insumo
 * propio de un color (por ejemplo, la concha negra) no termina en la variante amarilla.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AplicarInsumosVariantesDTO {

    @NotEmpty(message = "Elige al menos una variante destino")
    private List<Long> productosDestinoIds;

    @NotEmpty(message = "Elige al menos un insumo")
    private List<@Valid ProductoInsumoCreateDTO> insumos;

    /** Si es true, agrega a la variante destino los insumos que no tenga. */
    private boolean agregarFaltantes;
}
