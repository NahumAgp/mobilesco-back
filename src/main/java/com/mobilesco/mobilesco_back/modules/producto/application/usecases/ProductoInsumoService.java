package com.mobilesco.mobilesco_back.modules.producto.application.usecases;

import com.mobilesco.mobilesco_back.modules.shared.application.costos.CostoDecimal;
import java.math.BigDecimal;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.mobilesco.mobilesco_back.dto.common.PageResponseDTO;
import com.mobilesco.mobilesco_back.modules.producto.infrastructure.in.api.dtos.ProductoInsumoCreateDTO;
import com.mobilesco.mobilesco_back.modules.producto.infrastructure.in.api.dtos.ProductoInsumoResponseDTO;
import com.mobilesco.mobilesco_back.modules.producto.infrastructure.in.api.dtos.AplicacionInsumosNivelResponseDTO;
import com.mobilesco.mobilesco_back.modules.producto.infrastructure.in.api.dtos.AplicacionVariantesResponseDTO;
import com.mobilesco.mobilesco_back.modules.producto.infrastructure.in.api.dtos.PegarEstructuraResponseDTO;
import com.mobilesco.mobilesco_back.modules.producto.infrastructure.in.api.dtos.PegarInsumosDTO;
import com.mobilesco.mobilesco_back.modules.producto.infrastructure.in.api.dtos.AplicarInsumosVariantesDTO;
import com.mobilesco.mobilesco_back.modules.shared.application.exceptions.ResourceNotFoundException;
import com.mobilesco.mobilesco_back.modules.shared.application.exceptions.ValidationException;
import com.mobilesco.mobilesco_back.modules.insumo.domain.models.InsumoModel;
import com.mobilesco.mobilesco_back.modules.producto.domain.models.ProductoInsumoModel;
import com.mobilesco.mobilesco_back.modules.producto.domain.models.ProductoModel;
import com.mobilesco.mobilesco_back.modules.insumo.infrastructure.out.persistence.repositories.InsumoRepository;
import com.mobilesco.mobilesco_back.modules.producto.infrastructure.out.persistence.repositories.ProductoInsumoRepository;
import com.mobilesco.mobilesco_back.modules.producto.infrastructure.out.persistence.repositories.ProductoRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
@RequiredArgsConstructor
public class ProductoInsumoService {

    private final ProductoInsumoRepository productoInsumoRepository;
    private final ProductoRepository productoRepository;
    private final InsumoRepository insumoRepository;

    @Transactional
    public ProductoInsumoResponseDTO agregarInsumoAProducto(
            Long productoId, 
            ProductoInsumoCreateDTO dto) {
        
        log.info("Agregando insumo a producto - Producto ID: {}, Insumo ID: {}", 
                 productoId, dto.getInsumoId());
        
        ProductoModel producto = productoRepository.findById(productoId)
                .orElseThrow(() -> new ResourceNotFoundException("Producto no encontrado"));
        
        InsumoModel insumo = insumoRepository.findById(dto.getInsumoId())
                .orElseThrow(() -> new ResourceNotFoundException("Insumo no encontrado"));
        
        // Verificar si ya existe
        boolean existe = producto.getInsumos().stream()
                .anyMatch(i -> i.getInsumo().getId().equals(dto.getInsumoId()));
        
        if (existe) {
            throw new ValidationException("El insumo ya está agregado a este producto");
        }
        
        ProductoInsumoModel productoInsumo = ProductoInsumoModel.builder()
                .producto(producto)
                .insumo(insumo)
                .cantidad(dto.getCantidad())
                .desperdicioPorcentaje(dto.getDesperdicioPorcentaje() != null ? 
                                       dto.getDesperdicioPorcentaje() : 0.0)
                .observaciones(dto.getObservaciones())
                .build();
        
        ProductoInsumoModel saved = productoInsumoRepository.save(productoInsumo);
        log.info("Insumo agregado correctamente");
        
        return mapToResponseDTO(saved);
    }

    @Transactional(readOnly = true)
    public List<ProductoInsumoResponseDTO> listarPorProducto(Long productoId) {
        return productoInsumoRepository.findByProductoId(productoId)
                .stream()
                .map(this::mapToResponseDTO)
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public PageResponseDTO<ProductoInsumoResponseDTO> listarPorProductoPaginado(Long productoId, Pageable pageable) {
        Page<ProductoInsumoResponseDTO> page = productoInsumoRepository.findByProductoId(productoId, pageable)
                .map(this::mapToResponseDTO);

        return new PageResponseDTO<>(
                page.getContent(),
                page.getNumber(),
                page.getSize(),
                page.getTotalElements(),
                page.getTotalPages()
        );
    }

    @Transactional
    public void eliminarInsumoDeProducto(Long productoId, Long insumoId) {
        log.info("Eliminando insumo de producto - Producto ID: {}, Insumo ID: {}", 
                 productoId, insumoId);
        
        List<ProductoInsumoModel> items = productoInsumoRepository.findByProductoId(productoId);
        
        ProductoInsumoModel item = items.stream()
                .filter(i -> i.getInsumo().getId().equals(insumoId))
                .findFirst()
                .orElseThrow(() -> new ResourceNotFoundException(
                        "El insumo no está asociado a este producto"));
        
        productoInsumoRepository.delete(item);
        log.info("Insumo eliminado correctamente");
    }

    @Transactional
    public List<ProductoInsumoResponseDTO> agregarInsumosMasivo(
            Long productoId,
            List<ProductoInsumoCreateDTO> insumosDTO) {
        
        log.info("Agregando {} insumos al producto ID: {}", insumosDTO.size(), productoId);
        
        ProductoModel producto = productoRepository.findById(productoId)
                .orElseThrow(() -> new ResourceNotFoundException("Producto no encontrado"));
        
        List<ProductoInsumoResponseDTO> resultados = new ArrayList<>();
        List<String> errores = new ArrayList<>();
        
        for (ProductoInsumoCreateDTO dto : insumosDTO) {
            try {
                // Validar insumo existente
                InsumoModel insumo = insumoRepository.findById(dto.getInsumoId())
                        .orElseThrow(() -> new ResourceNotFoundException("Insumo no encontrado con id: " + dto.getInsumoId()));
                
                // Verificar si ya existe
                boolean existe = producto.getInsumos().stream()
                        .anyMatch(i -> i.getInsumo().getId().equals(dto.getInsumoId()));
                
                if (existe) {
                    errores.add("El insumo '" + insumo.getNombre() + "' ya está agregado");
                    continue;
                }
                
                // Crear nuevo
                ProductoInsumoModel productoInsumo = ProductoInsumoModel.builder()
                        .producto(producto)
                        .insumo(insumo)
                        .cantidad(dto.getCantidad())
                        .desperdicioPorcentaje(dto.getDesperdicioPorcentaje() != null ? 
                                               dto.getDesperdicioPorcentaje() : 0.0)
                        .observaciones(dto.getObservaciones())
                        .build();
                
                ProductoInsumoModel saved = productoInsumoRepository.save(productoInsumo);
                resultados.add(mapToResponseDTO(saved));
                
            } catch (Exception e) {
                errores.add("Error con insumo ID " + dto.getInsumoId() + ": " + e.getMessage());
            }
        }
        
        if (!errores.isEmpty()) {
            log.warn("Se completó con errores: {}", errores);
            if (resultados.isEmpty()) {
                throw new ValidationException("No se pudo agregar ningún insumo: " + errores);
            }
        }
        
        log.info("Se agregaron {} insumos correctamente", resultados.size());
        return resultados;
    }

    // =====================================================
    // 🔴 NUEVO MÉTODO: ACTUALIZAR INSUMO
    // =====================================================
    
    @Transactional
    public ProductoInsumoResponseDTO actualizarInsumo(
            Long productoId, 
            Long insumoId, 
            ProductoInsumoCreateDTO dto) {
        
        log.info("Actualizando insumo de producto - Producto ID: {}, Insumo ID: {}", 
                 productoId, insumoId);
        
        // Buscar la relación producto-insumo
        List<ProductoInsumoModel> items = productoInsumoRepository.findByProductoId(productoId);
        
        ProductoInsumoModel item = items.stream()
                .filter(i -> i.getInsumo().getId().equals(insumoId))
                .findFirst()
                .orElseThrow(() -> new ResourceNotFoundException(
                        "El insumo no está asociado a este producto"));
        
        // Actualizar campos
        if (dto.getCantidad() != null) {
            item.setCantidad(dto.getCantidad());
        }
        
        if (dto.getDesperdicioPorcentaje() != null) {
            item.setDesperdicioPorcentaje(dto.getDesperdicioPorcentaje());
        }
        
        if (dto.getObservaciones() != null) {
            item.setObservaciones(dto.getObservaciones());
        }
        
        ProductoInsumoModel updated = productoInsumoRepository.save(item);
        log.info("Insumo actualizado correctamente");
        
        return mapToResponseDTO(updated);
    }

    @Transactional
    public AplicacionInsumosNivelResponseDTO aplicarCantidadesMismoNivel(
            Long productoId,
            List<ProductoInsumoCreateDTO> insumosDTO) {
        ProductoModel productoOrigen = productoRepository.findById(productoId)
                .orElseThrow(() -> new ResourceNotFoundException("Producto no encontrado"));

        if (productoOrigen.getModelo() == null || productoOrigen.getNivel() == null) {
            throw new ValidationException(
                    "El producto debe tener modelo y nivel asignados para aplicar las cantidades a sus variantes");
        }
        if (insumosDTO == null || insumosDTO.isEmpty()) {
            throw new ValidationException("Captura al menos una cantidad de insumo");
        }

        Map<Long, ProductoInsumoCreateDTO> cantidades = new LinkedHashMap<>();
        for (ProductoInsumoCreateDTO dto : insumosDTO) {
            if (cantidades.putIfAbsent(dto.getInsumoId(), dto) != null) {
                throw new ValidationException("No se puede repetir el mismo insumo");
            }
        }

        Map<Long, ProductoInsumoModel> insumosOrigen = productoInsumoRepository.findByProductoId(productoId)
                .stream()
                .collect(Collectors.toMap(item -> item.getInsumo().getId(), Function.identity()));
        for (Long insumoId : cantidades.keySet()) {
            if (!insumosOrigen.containsKey(insumoId)) {
                throw new ValidationException("El insumo " + insumoId + " no pertenece al producto de origen");
            }
        }

        List<ProductoModel> productos = productoRepository.findByModeloIdAndNivelId(
                productoOrigen.getModelo().getId(), productoOrigen.getNivel().getId());
        if (productos.stream().noneMatch(producto -> producto.getId().equals(productoId))) {
            productos = new ArrayList<>(productos);
            productos.add(productoOrigen);
        }

        for (ProductoModel producto : productos) {
            Map<Long, ProductoInsumoModel> insumosProducto = new HashMap<>();
            productoInsumoRepository.findByProductoId(producto.getId())
                    .forEach(item -> insumosProducto.put(item.getInsumo().getId(), item));

            List<ProductoInsumoModel> actualizados = new ArrayList<>();
            for (Map.Entry<Long, ProductoInsumoCreateDTO> entry : cantidades.entrySet()) {
                ProductoInsumoCreateDTO dto = entry.getValue();
                ProductoInsumoModel origen = insumosOrigen.get(entry.getKey());
                ProductoInsumoModel destino = insumosProducto.get(entry.getKey());
                if (destino == null) {
                    destino = ProductoInsumoModel.builder()
                            .producto(producto)
                            .insumo(origen.getInsumo())
                            .observaciones(origen.getObservaciones())
                            .build();
                }
                destino.setCantidad(dto.getCantidad());
                destino.setDesperdicioPorcentaje(dto.getDesperdicioPorcentaje() == null
                        ? 0.0
                        : dto.getDesperdicioPorcentaje());
                actualizados.add(destino);
            }
            productoInsumoRepository.saveAll(actualizados);
        }

        return AplicacionInsumosNivelResponseDTO.builder()
                .modeloId(productoOrigen.getModelo().getId())
                .nivelId(productoOrigen.getNivel().getId())
                .nivelNombre(productoOrigen.getNivel().getNombre())
                .productosActualizados(productos.size())
                .productosSku(productos.stream().map(ProductoModel::getSku).sorted().toList())
                .build();
    }

    /**
     * Copia cantidad y desperdicio de los insumos elegidos a las variantes destino.
     * Sin {@code agregarFaltantes} solo actualiza insumos que la variante ya tiene, para no
     * llevar insumos propios de un color (p. ej. la concha negra) a otra variante.
     */
    @Transactional
    public AplicacionVariantesResponseDTO aplicarAVariantes(Long productoId, AplicarInsumosVariantesDTO dto) {
        ProductoModel origen = productoRepository.findById(productoId)
                .orElseThrow(() -> new ResourceNotFoundException("Producto no encontrado"));
        if (dto == null || dto.getInsumos() == null || dto.getInsumos().isEmpty()) {
            throw new ValidationException("Elige al menos un insumo");
        }
        List<ProductoModel> destinos = VariantesDestino.resolver(
                productoRepository, origen, dto.getProductosDestinoIds());

        Map<Long, ProductoInsumoCreateDTO> cantidades = new LinkedHashMap<>();
        for (ProductoInsumoCreateDTO item : dto.getInsumos()) {
            if (cantidades.putIfAbsent(item.getInsumoId(), item) != null) {
                throw new ValidationException("No se puede repetir el mismo insumo");
            }
        }
        Map<Long, ProductoInsumoModel> insumosOrigen = productoInsumoRepository.findByProductoId(productoId)
                .stream()
                .collect(Collectors.toMap(item -> item.getInsumo().getId(), Function.identity(), (a, b) -> a));
        for (Long insumoId : cantidades.keySet()) {
            if (!insumosOrigen.containsKey(insumoId)) {
                throw new ValidationException("El insumo " + insumoId + " no pertenece al producto de origen");
            }
        }

        int actualizados = 0;
        int agregados = 0;
        int omitidos = 0;
        for (ProductoModel destino : destinos) {
            Map<Long, ProductoInsumoModel> insumosDestino = new HashMap<>();
            productoInsumoRepository.findByProductoId(destino.getId())
                    .forEach(item -> insumosDestino.putIfAbsent(item.getInsumo().getId(), item));

            List<ProductoInsumoModel> guardar = new ArrayList<>();
            for (Map.Entry<Long, ProductoInsumoCreateDTO> entry : cantidades.entrySet()) {
                ProductoInsumoModel renglon = insumosDestino.get(entry.getKey());
                if (renglon == null) {
                    if (!dto.isAgregarFaltantes()) {
                        omitidos++;
                        continue;
                    }
                    ProductoInsumoModel origenRenglon = insumosOrigen.get(entry.getKey());
                    renglon = ProductoInsumoModel.builder()
                            .producto(destino)
                            .insumo(origenRenglon.getInsumo())
                            .observaciones(origenRenglon.getObservaciones())
                            .build();
                    agregados++;
                } else {
                    actualizados++;
                }
                renglon.setCantidad(entry.getValue().getCantidad());
                renglon.setDesperdicioPorcentaje(entry.getValue().getDesperdicioPorcentaje() == null
                        ? 0.0
                        : entry.getValue().getDesperdicioPorcentaje());
                guardar.add(renglon);
            }
            productoInsumoRepository.saveAll(guardar);
        }

        return AplicacionVariantesResponseDTO.builder()
                .productosActualizados(destinos.size())
                .renglonesActualizados(actualizados)
                .renglonesAgregados(agregados)
                .renglonesOmitidos(omitidos)
                .productosSku(destinos.stream().map(ProductoModel::getSku).sorted().toList())
                .build();
    }

    /**
     * Pega en un producto los insumos copiados de otra hoja de costos, sin importar el modelo.
     * Actualiza los que ya tiene, agrega los que faltan y, si se pide reemplazar, quita los demas.
     */
    @Transactional
    public PegarEstructuraResponseDTO pegarInsumos(Long productoId, PegarInsumosDTO dto) {
        ProductoModel producto = productoRepository.findById(productoId)
                .orElseThrow(() -> new ResourceNotFoundException("Producto no encontrado"));
        if (dto == null || dto.getInsumos() == null || dto.getInsumos().isEmpty()) {
            throw new ValidationException("No hay insumos para pegar");
        }
        Map<Long, ProductoInsumoCreateDTO> copiados = new LinkedHashMap<>();
        for (ProductoInsumoCreateDTO item : dto.getInsumos()) {
            if (item == null || item.getInsumoId() == null) {
                throw new ValidationException("El insumo es obligatorio");
            }
            if (item.getCantidad() == null || item.getCantidad() <= 0) {
                throw new ValidationException("La cantidad debe ser mayor a 0");
            }
            if (copiados.putIfAbsent(item.getInsumoId(), item) != null) {
                throw new ValidationException("No se puede repetir el mismo insumo");
            }
        }

        Map<Long, ProductoInsumoModel> actuales = new HashMap<>();
        List<ProductoInsumoModel> sobrantes = new ArrayList<>();
        for (ProductoInsumoModel item : productoInsumoRepository.findByProductoId(productoId)) {
            Long insumoId = item.getInsumo().getId();
            if (copiados.containsKey(insumoId) && !actuales.containsKey(insumoId)) {
                actuales.put(insumoId, item);
            } else {
                sobrantes.add(item);
            }
        }

        int actualizados = 0;
        int agregados = 0;
        List<ProductoInsumoModel> guardar = new ArrayList<>();
        for (Map.Entry<Long, ProductoInsumoCreateDTO> entry : copiados.entrySet()) {
            ProductoInsumoModel renglon = actuales.get(entry.getKey());
            if (renglon == null) {
                InsumoModel insumo = insumoRepository.findById(entry.getKey())
                        .orElseThrow(() -> new ResourceNotFoundException("Insumo no encontrado: " + entry.getKey()));
                renglon = ProductoInsumoModel.builder()
                        .producto(producto)
                        .insumo(insumo)
                        .observaciones(entry.getValue().getObservaciones())
                        .build();
                agregados++;
            } else {
                actualizados++;
            }
            renglon.setCantidad(entry.getValue().getCantidad());
            Double desperdicio = entry.getValue().getDesperdicioPorcentaje();
            renglon.setDesperdicioPorcentaje(desperdicio == null ? 0.0 : desperdicio);
            guardar.add(renglon);
        }

        int quitados = 0;
        if (dto.isReemplazar() && !sobrantes.isEmpty()) {
            productoInsumoRepository.deleteAll(sobrantes);
            quitados = sobrantes.size();
        }
        productoInsumoRepository.saveAll(guardar);
        log.info("Insumos pegados en producto {}: {} actualizados, {} agregados, {} quitados",
                productoId, actualizados, agregados, quitados);

        return PegarEstructuraResponseDTO.builder()
                .renglonesActualizados(actualizados)
                .renglonesAgregados(agregados)
                .renglonesQuitados(quitados)
                .build();
    }

    // =====================================================
    // MÉTODO PRIVADO DE MAPEO
    // =====================================================
    
    private ProductoInsumoResponseDTO mapToResponseDTO(ProductoInsumoModel pi) {
    // 🔴 Obtener costo del Kardex
    Double costoUnitario = pi.getCostoUnitarioVigente();
    
    // Calcular cantidad con desperdicio
    Double cantidadConDesperdicio = pi.getCantidad() == null
            ? null
            : CostoDecimal.de(pi.getCantidad()).multiply(BigDecimal.ONE.add(
                    CostoDecimal.de(pi.getDesperdicioPorcentaje()).movePointLeft(2))).doubleValue();
    
    // Calcular subtotal
    Double subtotal = cantidadConDesperdicio == null ? null
            : CostoDecimal.de(cantidadConDesperdicio).multiply(CostoDecimal.de(costoUnitario)).doubleValue();
    
    return ProductoInsumoResponseDTO.builder()
            .id(pi.getId())
            .insumoId(pi.getInsumo().getId())
            .insumoNombre(pi.getInsumo().getNombre())
            .insumoCodigo(pi.getInsumo().getCodigo())
            .tipoInsumo(pi.getInsumo().getTipoInsumo())
            .conjunto(pi.getInsumo().isConjunto())
            .componentes(com.mobilesco.mobilesco_back.modules.insumo.application.usecases.ConjuntoInsumoService.componentes(pi.getInsumo()))
            .insumoUnidad(pi.getInsumo().getUnidadMedida().getSimbolo())
            .cantidad(pi.getCantidad())
            .desperdicioPorcentaje(pi.getDesperdicioPorcentaje())
            .cantidadConDesperdicio(cantidadConDesperdicio)
            .costoUnitario(costoUnitario)              
            .fechaCostoCotizacion(pi.getFechaCostoCotizacionVigente())
            .subtotal(subtotal)                          
            .observaciones(pi.getObservaciones())
            .fechaRegistro(pi.getFechaRegistro())
            .fechaActualizacion(pi.getFechaActualizacion())
            .build();
}

}
