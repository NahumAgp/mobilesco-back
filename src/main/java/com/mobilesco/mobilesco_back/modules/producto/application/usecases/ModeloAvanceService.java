package com.mobilesco.mobilesco_back.modules.producto.application.usecases;

import java.math.BigDecimal;
import java.util.Comparator;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.mobilesco.mobilesco_back.modules.cotizacion.application.usecases.CotizacionService;
import com.mobilesco.mobilesco_back.modules.cotizacion.infrastructure.in.api.dtos.ProductoCotizableDTO;
import com.mobilesco.mobilesco_back.modules.modelo.domain.models.ModeloModel;
import com.mobilesco.mobilesco_back.modules.modelo.infrastructure.out.persistence.repositories.ModeloRepository;
import com.mobilesco.mobilesco_back.modules.producto.domain.models.ProductoModel;
import com.mobilesco.mobilesco_back.modules.producto.infrastructure.in.api.dtos.ModeloAvanceDTO;
import com.mobilesco.mobilesco_back.modules.producto.infrastructure.in.api.dtos.ModeloAvanceDTO.VarianteAvanceDTO;
import com.mobilesco.mobilesco_back.modules.producto.infrastructure.out.persistence.repositories.ProductoRepository;
import com.mobilesco.mobilesco_back.modules.shared.application.exceptions.ResourceNotFoundException;

import lombok.RequiredArgsConstructor;

/**
 * Avance de un modelo: el alta de variantes no exige costos, así que aquí se
 * concentra lo que falta (imagen, insumos, operaciones, CIF) para poder cotizar.
 */
@Service
@RequiredArgsConstructor
public class ModeloAvanceService {

    private final ModeloRepository modeloRepository;
    private final ProductoRepository productoRepository;
    private final CotizacionService cotizacionService;

    @Transactional(readOnly = true)
    public ModeloAvanceDTO obtener(Long modeloId) {
        ModeloModel modelo = modeloRepository.findById(modeloId)
                .orElseThrow(() -> new ResourceNotFoundException("Modelo no encontrado"));

        List<VarianteAvanceDTO> variantes = productoRepository.findByModeloId(modeloId).stream()
                .sorted(Comparator.comparing(ProductoModel::getSku, Comparator.nullsLast(String::compareTo)))
                .map(this::evaluar)
                .toList();
        List<VarianteAvanceDTO> activas = variantes.stream().filter(VarianteAvanceDTO::isActivo).toList();

        return ModeloAvanceDTO.builder()
                .modeloId(modelo.getId())
                .modeloNombre(modelo.getNombre())
                .totalVariantes(activas.size())
                .listasParaCotizar((int) activas.stream().filter(VarianteAvanceDTO::isCotizable).count())
                .sinImagen((int) activas.stream().filter(v -> !v.isTieneImagen()).count())
                .variantes(variantes)
                .build();
    }

    private VarianteAvanceDTO evaluar(ProductoModel producto) {
        ProductoCotizableDTO evaluacion = cotizacionService.evaluarCotizable(producto);
        boolean activo = Boolean.TRUE.equals(producto.getActivo());
        return VarianteAvanceDTO.builder()
                .productoId(producto.getId())
                .sku(producto.getSku())
                .nombre(producto.getNombre())
                .categoria(producto.getNivel() == null ? null : producto.getNivel().getNombre())
                .material(producto.getMaterial() == null ? null : producto.getMaterial().getNombre())
                .color(producto.getColor() == null ? null : producto.getColor().getNombre())
                .activo(activo)
                .tieneImagen(evaluacion.getImagenPrincipalUrl() != null)
                .cotizable(activo && evaluacion.isCotizable())
                .costoTotal(evaluacion.getCostoTotal() == null ? BigDecimal.ZERO : evaluacion.getCostoTotal())
                .faltantes(evaluacion.getFaltantes() == null ? List.of() : evaluacion.getFaltantes())
                .build();
    }
}
