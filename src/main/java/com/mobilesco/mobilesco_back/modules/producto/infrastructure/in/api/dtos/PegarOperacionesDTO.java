package com.mobilesco.mobilesco_back.modules.producto.infrastructure.in.api.dtos;

import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Pega en un producto (de cualquier modelo) las operaciones copiadas de otra hoja de costos.
 * Las operaciones pegadas quedan primero, en el orden copiado; las demas del producto van despues.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PegarOperacionesDTO {

    @NotEmpty(message = "No hay operaciones para pegar")
    private List<@Valid ProductoOperacionCreateDTO> operaciones;

    /** Si es true, quita del producto las operaciones que no vienen en lo copiado. */
    private boolean reemplazar;
}
