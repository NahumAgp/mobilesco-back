package com.mobilesco.mobilesco_back.modules.producto.infrastructure.in.api.dtos;

import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Pega en un producto (de cualquier modelo) los insumos copiados de otra hoja de costos.
 * Agrega los que falten y actualiza cantidad y desperdicio de los que ya tiene.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PegarInsumosDTO {

    @NotEmpty(message = "No hay insumos para pegar")
    private List<@Valid ProductoInsumoCreateDTO> insumos;

    /** Si es true, quita del producto los insumos que no vienen en lo copiado. */
    private boolean reemplazar;
}
