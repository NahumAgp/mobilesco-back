package com.mobilesco.mobilesco_back.modules.modelo.application.usecases;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.mobilesco.mobilesco_back.modules.imagen.infrastructure.out.persistence.repositories.ImagenRepository;
import com.mobilesco.mobilesco_back.modules.modelo.domain.models.ModeloModel;
import com.mobilesco.mobilesco_back.modules.modelo.infrastructure.in.api.dtos.ModeloBuscadorDTO;
import com.mobilesco.mobilesco_back.modules.modelo.infrastructure.out.persistence.repositories.ModeloRepository;
import com.mobilesco.mobilesco_back.modules.producto.infrastructure.out.persistence.repositories.ProductoRepository;

/** Lista ligera de modelos activos con los SKU de sus productos y una foto, en tres consultas. */
@Service
public class ModeloBuscadorService {

    private final ModeloRepository modeloRepository;
    private final ProductoRepository productoRepository;
    private final ImagenRepository imagenRepository;

    public ModeloBuscadorService(ModeloRepository modeloRepository, ProductoRepository productoRepository,
            ImagenRepository imagenRepository) {
        this.modeloRepository = modeloRepository;
        this.productoRepository = productoRepository;
        this.imagenRepository = imagenRepository;
    }

    @Transactional(readOnly = true)
    public List<ModeloBuscadorDTO> listar() {
        Map<Long, String> fotoPorProducto = new HashMap<>();
        for (Object[] fila : imagenRepository.findUrlsPorProducto()) {
            fotoPorProducto.putIfAbsent((Long) fila[0], (String) fila[1]);
        }
        Map<Long, List<String>> skusPorModelo = new HashMap<>();
        Map<Long, String> fotoPorModelo = new HashMap<>();
        for (Object[] fila : productoRepository.findSkusActivosPorModelo()) {
            Long modeloId = (Long) fila[0];
            String sku = (String) fila[2];
            if (sku != null && !sku.isBlank()) skusPorModelo.computeIfAbsent(modeloId, id -> new ArrayList<>()).add(sku);
            String foto = fotoPorProducto.get((Long) fila[1]);
            if (foto != null) fotoPorModelo.putIfAbsent(modeloId, foto);
        }
        return modeloRepository.findByActivo(true).stream()
                .sorted(Comparator.comparing(ModeloModel::getNombre, String.CASE_INSENSITIVE_ORDER))
                .map(modelo -> {
                    var familia = modelo.getFamilia();
                    var linea = familia == null ? null : familia.getLinea();
                    String foto = modelo.getUrlImagen() != null && !modelo.getUrlImagen().isBlank()
                            ? modelo.getUrlImagen() : fotoPorModelo.get(modelo.getId());
                    return new ModeloBuscadorDTO(modelo.getId(), modelo.getCodigo(), modelo.getNombre(),
                            linea == null ? null : linea.getNombre(), familia == null ? null : familia.getNombre(),
                            modelo.getSubfamilia() == null ? null : modelo.getSubfamilia().getNombre(),
                            foto, skusPorModelo.getOrDefault(modelo.getId(), List.of()));
                })
                .toList();
    }
}
