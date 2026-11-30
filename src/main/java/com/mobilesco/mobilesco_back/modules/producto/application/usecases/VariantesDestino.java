package com.mobilesco.mobilesco_back.modules.producto.application.usecases;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

import com.mobilesco.mobilesco_back.modules.producto.domain.models.ProductoModel;
import com.mobilesco.mobilesco_back.modules.producto.infrastructure.out.persistence.repositories.ProductoRepository;
import com.mobilesco.mobilesco_back.modules.shared.application.exceptions.ResourceNotFoundException;
import com.mobilesco.mobilesco_back.modules.shared.application.exceptions.ValidationException;

/** Valida las variantes elegidas como destino al copiar la estructura de costos de una variante. */
final class VariantesDestino {

    private VariantesDestino() {
    }

    static List<ProductoModel> resolver(ProductoRepository productoRepository, ProductoModel origen, List<Long> ids) {
        if (origen.getModelo() == null) {
            throw new ValidationException("El producto debe tener modelo asignado para copiar a sus variantes");
        }
        Set<Long> unicos = new LinkedHashSet<>();
        if (ids != null) {
            ids.stream().filter(Objects::nonNull).forEach(unicos::add);
        }
        if (unicos.isEmpty()) {
            throw new ValidationException("Elige al menos una variante destino");
        }
        if (unicos.contains(origen.getId())) {
            throw new ValidationException("La variante de origen no puede ser también destino");
        }

        List<ProductoModel> destinos = productoRepository.findAllById(unicos);
        if (destinos.size() != unicos.size()) {
            throw new ResourceNotFoundException("Alguna de las variantes destino no existe");
        }
        Long modeloId = origen.getModelo().getId();
        for (ProductoModel destino : destinos) {
            if (destino.getModelo() == null || !Objects.equals(destino.getModelo().getId(), modeloId)) {
                throw new ValidationException("Solo se puede copiar a variantes del mismo modelo: " + destino.getSku());
            }
        }
        return destinos;
    }
}
