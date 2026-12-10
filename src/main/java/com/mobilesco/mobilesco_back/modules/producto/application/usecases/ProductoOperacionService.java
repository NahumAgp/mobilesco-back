package com.mobilesco.mobilesco_back.modules.producto.application.usecases;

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
import com.mobilesco.mobilesco_back.modules.producto.infrastructure.in.api.dtos.AplicacionOperacionesNivelResponseDTO;
import com.mobilesco.mobilesco_back.modules.producto.infrastructure.in.api.dtos.AplicacionVariantesResponseDTO;
import com.mobilesco.mobilesco_back.modules.producto.infrastructure.in.api.dtos.AplicarOperacionesVariantesDTO;
import com.mobilesco.mobilesco_back.modules.producto.infrastructure.in.api.dtos.PegarEstructuraResponseDTO;
import com.mobilesco.mobilesco_back.modules.producto.infrastructure.in.api.dtos.PegarOperacionesDTO;
import com.mobilesco.mobilesco_back.modules.producto.infrastructure.in.api.dtos.ProductoOperacionCreateDTO;
import com.mobilesco.mobilesco_back.modules.producto.infrastructure.in.api.dtos.ProductoOperacionResponseDTO;
import com.mobilesco.mobilesco_back.modules.shared.application.exceptions.ResourceNotFoundException;
import com.mobilesco.mobilesco_back.modules.shared.application.exceptions.ValidationException;
import com.mobilesco.mobilesco_back.modules.operacion.domain.models.OperacionModel;
import com.mobilesco.mobilesco_back.modules.producto.domain.models.ProductoModel;
import com.mobilesco.mobilesco_back.modules.producto.domain.models.ProductoOperacionModel;
import com.mobilesco.mobilesco_back.modules.operacion.infrastructure.out.persistence.repositories.OperacionRepository;
import com.mobilesco.mobilesco_back.modules.producto.infrastructure.out.persistence.repositories.ProductoOperacionRepository;
import com.mobilesco.mobilesco_back.modules.producto.infrastructure.out.persistence.repositories.ProductoRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
@RequiredArgsConstructor
public class ProductoOperacionService {

    private final ProductoOperacionRepository productoOperacionRepository;
    private final ProductoRepository productoRepository;
    private final OperacionRepository operacionRepository;

    @Transactional
    public List<ProductoOperacionResponseDTO> agregarOperacionesMasivo(
            Long productoId, 
            List<ProductoOperacionCreateDTO> dtoList) {
        
        Long productoIdValidado = validarProductoId(productoId);

        if (dtoList == null || dtoList.isEmpty()) {
            throw new ValidationException("Debe proporcionar al menos una operación");
        }

        log.info("Agregando {} operaciones al producto ID: {}", dtoList.size(), productoIdValidado);
        
        ProductoModel producto = productoRepository.findById(productoIdValidado)
                .orElseThrow(() -> new ResourceNotFoundException("Producto no encontrado"));

        List<ProductoOperacionModel> operacionesAGuardar = dtoList.stream()
                .map(dto -> {
                    if (dto == null) {
                        throw new ValidationException("La operación no puede ser nula");
                    }

                    Long operacionId = dto.getOperacionId();
                    if (operacionId == null) {
                        throw new ValidationException("El ID de la operación es requerido");
                    }

                    Integer cantidadDto = dto.getCantidad();
                    if (cantidadDto == null) {
                        throw new ValidationException("La cantidad es requerida");
                    }
                    Integer cantidad = cantidadDto;
                    if (cantidad < 1) {
                        throw new ValidationException("La cantidad mínima es 1");
                    }

                    Integer ordenDto = dto.getOrden();
                    Integer orden = ordenDto != null ? ordenDto : 0;

                    OperacionModel operacion = operacionRepository.findById(operacionId)
                            .orElseThrow(() -> new ResourceNotFoundException(
                                "Operación no encontrada con ID: " + operacionId));

                    if (productoOperacionRepository.existsByProductoIdAndOperacionId(productoIdValidado, operacionId)) {
                        throw new ValidationException(
                            "La operación " + operacion.getNombre() + " ya existe en el producto");
                    }

                    ProductoOperacionModel nuevaOperacion = ProductoOperacionModel.builder()
                            .producto(producto)
                            .operacion(operacion)
                            .cantidad(cantidad)
                            .orden(orden)
                            .observaciones(dto.getObservaciones())
                            .instruccionesTecnicas(dto.getInstruccionesTecnicas())
                            .indicacionesCorte(dto.getIndicacionesCorte())
                            .indicacionesDoblez(dto.getIndicacionesDoblez())
                            .criteriosCalidad(dto.getCriteriosCalidad())
                            .activo(true)
                            .build();
                    
                    // 🔴 ¡AQUÍ LLAMAS AL MÉTODO DE LA ENTIDAD!
                    nuevaOperacion.calcularTotales();  // ✅ Esto funciona
                    
                    return nuevaOperacion;
                })
                .collect(Collectors.toList());

        List<ProductoOperacionModel> saved = productoOperacionRepository.saveAll(operacionesAGuardar);
        log.info("{} operaciones agregadas correctamente", saved.size());

        return saved.stream()
                .map(this::mapToResponseDTO)
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public List<ProductoOperacionResponseDTO> listarPorProducto(Long productoId) {
        Long productoIdValidado = validarProductoId(productoId);

        return productoOperacionRepository.findByProductoIdOrderByOrdenAsc(productoIdValidado)
                .stream()
                .map(this::mapToResponseDTO)
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public PageResponseDTO<ProductoOperacionResponseDTO> listarPorProductoPaginado(Long productoId, Pageable pageable) {
        Long productoIdValidado = validarProductoId(productoId);
        Page<ProductoOperacionResponseDTO> page = productoOperacionRepository.findByProductoId(productoIdValidado, pageable)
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
    public void eliminarOperacionDeProducto(Long productoId, Long operacionId) {
        Long productoIdValidado = validarProductoId(productoId);
        Long operacionIdValidado = validarOperacionId(operacionId);

        log.info("Eliminando operación ID: {} del producto ID: {}", operacionIdValidado, productoIdValidado);
        
        ProductoOperacionModel po = productoOperacionRepository
                .findByProductoIdAndOperacionId(productoIdValidado, operacionIdValidado)
                .orElseThrow(() -> new ResourceNotFoundException(
                    "Operación no encontrada en el producto"));

        productoOperacionRepository.delete(po);
        log.info("Operación eliminada correctamente");
    }

    @Transactional
    public ProductoOperacionResponseDTO actualizarOperacion(
            Long productoId,
            Long operacionId,
            ProductoOperacionCreateDTO dto) {
        Long productoIdValidado = validarProductoId(productoId);
        Long operacionIdValidado = validarOperacionId(operacionId);
        ProductoOperacionModel productoOperacion = productoOperacionRepository
                .findByProductoIdAndOperacionId(productoIdValidado, operacionIdValidado)
                .orElseThrow(() -> new ResourceNotFoundException("Operacion no encontrada en el producto"));

        productoOperacion.setCantidad(dto.getCantidad());
        productoOperacion.setObservaciones(dto.getObservaciones());
        productoOperacion.setInstruccionesTecnicas(dto.getInstruccionesTecnicas());
        productoOperacion.setIndicacionesCorte(dto.getIndicacionesCorte());
        productoOperacion.setIndicacionesDoblez(dto.getIndicacionesDoblez());
        productoOperacion.setCriteriosCalidad(dto.getCriteriosCalidad());
        if (dto.getOrden() != null) {
            productoOperacion.setOrden(dto.getOrden());
        }
        productoOperacion.calcularTotales();
        return mapToResponseDTO(productoOperacionRepository.save(productoOperacion));
    }

    @Transactional
    public AplicacionOperacionesNivelResponseDTO aplicarCantidadesMismoNivel(
            Long productoId,
            List<ProductoOperacionCreateDTO> operacionesDTO) {
        Long productoIdValidado = validarProductoId(productoId);
        ProductoModel productoOrigen = productoRepository.findById(productoIdValidado)
                .orElseThrow(() -> new ResourceNotFoundException("Producto no encontrado"));

        if (productoOrigen.getModelo() == null || productoOrigen.getNivel() == null) {
            throw new ValidationException(
                    "El producto debe tener modelo y nivel asignados para aplicar las operaciones a sus variantes");
        }
        if (operacionesDTO == null || operacionesDTO.isEmpty()) {
            throw new ValidationException("Captura al menos una cantidad de operación");
        }

        Map<Long, ProductoOperacionCreateDTO> cantidades = new LinkedHashMap<>();
        for (ProductoOperacionCreateDTO dto : operacionesDTO) {
            if (cantidades.putIfAbsent(dto.getOperacionId(), dto) != null) {
                throw new ValidationException("No se puede repetir la misma operación");
            }
        }

        Map<Long, ProductoOperacionModel> operacionesOrigen = productoOperacionRepository
                .findByProductoIdOrderByOrdenAsc(productoIdValidado)
                .stream()
                .collect(Collectors.toMap(item -> item.getOperacion().getId(), Function.identity()));
        for (Long operacionId : cantidades.keySet()) {
            if (!operacionesOrigen.containsKey(operacionId)) {
                throw new ValidationException(
                        "La operación " + operacionId + " no pertenece al producto de origen");
            }
        }

        List<ProductoModel> productos = productoRepository.findByModeloIdAndNivelId(
                productoOrigen.getModelo().getId(), productoOrigen.getNivel().getId());
        if (productos.stream().noneMatch(producto -> producto.getId().equals(productoIdValidado))) {
            productos = new ArrayList<>(productos);
            productos.add(productoOrigen);
        }

        for (ProductoModel producto : productos) {
            Map<Long, ProductoOperacionModel> operacionesProducto = new HashMap<>();
            productoOperacionRepository.findByProductoIdOrderByOrdenAsc(producto.getId())
                    .forEach(item -> operacionesProducto.put(item.getOperacion().getId(), item));

            List<ProductoOperacionModel> actualizadas = new ArrayList<>();
            for (Map.Entry<Long, ProductoOperacionCreateDTO> entry : cantidades.entrySet()) {
                ProductoOperacionCreateDTO dto = entry.getValue();
                ProductoOperacionModel origen = operacionesOrigen.get(entry.getKey());
                ProductoOperacionModel destino = operacionesProducto.get(entry.getKey());
                if (destino == null) {
                    destino = ProductoOperacionModel.builder()
                            .producto(producto)
                            .operacion(origen.getOperacion())
                            .observaciones(origen.getObservaciones())
                            .instruccionesTecnicas(origen.getInstruccionesTecnicas())
                            .indicacionesCorte(origen.getIndicacionesCorte())
                            .indicacionesDoblez(origen.getIndicacionesDoblez())
                            .criteriosCalidad(origen.getCriteriosCalidad())
                            .activo(true)
                            .build();
                }
                destino.setCantidad(dto.getCantidad());
                destino.setOrden(dto.getOrden() == null ? origen.getOrden() : dto.getOrden());
                if (dto.getObservaciones() != null) {
                    destino.setObservaciones(dto.getObservaciones());
                }
                if (dto.getInstruccionesTecnicas() != null) {
                    destino.setInstruccionesTecnicas(dto.getInstruccionesTecnicas());
                }
                if (dto.getIndicacionesCorte() != null) destino.setIndicacionesCorte(dto.getIndicacionesCorte());
                if (dto.getIndicacionesDoblez() != null) destino.setIndicacionesDoblez(dto.getIndicacionesDoblez());
                if (dto.getCriteriosCalidad() != null) destino.setCriteriosCalidad(dto.getCriteriosCalidad());
                destino.calcularTotales();
                actualizadas.add(destino);
            }
            productoOperacionRepository.saveAll(actualizadas);
        }

        return AplicacionOperacionesNivelResponseDTO.builder()
                .modeloId(productoOrigen.getModelo().getId())
                .nivelId(productoOrigen.getNivel().getId())
                .nivelNombre(productoOrigen.getNivel().getNombre())
                .productosActualizados(productos.size())
                .productosSku(productos.stream().map(ProductoModel::getSku).sorted().toList())
                .build();
    }

    /**
     * Copia cantidad y orden de las operaciones elegidas a las variantes destino.
     * Sin {@code agregarFaltantes} solo actualiza operaciones que la variante ya tiene.
     */
    @Transactional
    public AplicacionVariantesResponseDTO aplicarAVariantes(Long productoId, AplicarOperacionesVariantesDTO dto) {
        Long productoIdValidado = validarProductoId(productoId);
        ProductoModel origen = productoRepository.findById(productoIdValidado)
                .orElseThrow(() -> new ResourceNotFoundException("Producto no encontrado"));
        if (dto == null || dto.getOperaciones() == null || dto.getOperaciones().isEmpty()) {
            throw new ValidationException("Elige al menos una operación");
        }
        List<ProductoModel> destinos = VariantesDestino.resolver(
                productoRepository, origen, dto.getProductosDestinoIds());

        Map<Long, ProductoOperacionCreateDTO> cantidades = new LinkedHashMap<>();
        for (ProductoOperacionCreateDTO item : dto.getOperaciones()) {
            if (cantidades.putIfAbsent(item.getOperacionId(), item) != null) {
                throw new ValidationException("No se puede repetir la misma operación");
            }
        }
        Map<Long, ProductoOperacionModel> operacionesOrigen = productoOperacionRepository
                .findByProductoIdOrderByOrdenAsc(productoIdValidado)
                .stream()
                .collect(Collectors.toMap(item -> item.getOperacion().getId(), Function.identity(), (a, b) -> a));
        for (Long operacionId : cantidades.keySet()) {
            if (!operacionesOrigen.containsKey(operacionId)) {
                throw new ValidationException("La operación " + operacionId + " no pertenece al producto de origen");
            }
        }

        int actualizadas = 0;
        int agregadas = 0;
        int omitidas = 0;
        for (ProductoModel destino : destinos) {
            Map<Long, ProductoOperacionModel> operacionesDestino = new HashMap<>();
            productoOperacionRepository.findByProductoIdOrderByOrdenAsc(destino.getId())
                    .forEach(item -> operacionesDestino.putIfAbsent(item.getOperacion().getId(), item));

            List<ProductoOperacionModel> guardar = new ArrayList<>();
            for (Map.Entry<Long, ProductoOperacionCreateDTO> entry : cantidades.entrySet()) {
                ProductoOperacionModel origenRenglon = operacionesOrigen.get(entry.getKey());
                ProductoOperacionModel renglon = operacionesDestino.get(entry.getKey());
                if (renglon == null) {
                    if (!dto.isAgregarFaltantes()) {
                        omitidas++;
                        continue;
                    }
                    renglon = ProductoOperacionModel.builder()
                            .producto(destino)
                            .operacion(origenRenglon.getOperacion())
                            .observaciones(origenRenglon.getObservaciones())
                            .instruccionesTecnicas(origenRenglon.getInstruccionesTecnicas())
                            .indicacionesCorte(origenRenglon.getIndicacionesCorte())
                            .indicacionesDoblez(origenRenglon.getIndicacionesDoblez())
                            .criteriosCalidad(origenRenglon.getCriteriosCalidad())
                            .activo(true)
                            .build();
                    agregadas++;
                } else {
                    actualizadas++;
                }
                ProductoOperacionCreateDTO valores = entry.getValue();
                renglon.setCantidad(valores.getCantidad());
                renglon.setOrden(valores.getOrden() == null ? origenRenglon.getOrden() : valores.getOrden());
                renglon.calcularTotales();
                guardar.add(renglon);
            }
            productoOperacionRepository.saveAll(guardar);
        }

        return AplicacionVariantesResponseDTO.builder()
                .productosActualizados(destinos.size())
                .renglonesActualizados(actualizadas)
                .renglonesAgregados(agregadas)
                .renglonesOmitidos(omitidas)
                .productosSku(destinos.stream().map(ProductoModel::getSku).sorted().toList())
                .build();
    }

    /**
     * Pega en un producto las operaciones copiadas de otra hoja de costos, sin importar el modelo.
     * Las pegadas quedan primero en el orden copiado; las que el producto ya tenia y no venian
     * se conservan despues (o se quitan si se pide reemplazar).
     */
    @Transactional
    public PegarEstructuraResponseDTO pegarOperaciones(Long productoId, PegarOperacionesDTO dto) {
        Long productoIdValidado = validarProductoId(productoId);
        ProductoModel producto = productoRepository.findById(productoIdValidado)
                .orElseThrow(() -> new ResourceNotFoundException("Producto no encontrado"));
        if (dto == null || dto.getOperaciones() == null || dto.getOperaciones().isEmpty()) {
            throw new ValidationException("No hay operaciones para pegar");
        }
        Map<Long, ProductoOperacionCreateDTO> copiadas = new LinkedHashMap<>();
        for (ProductoOperacionCreateDTO item : dto.getOperaciones()) {
            if (item == null || item.getOperacionId() == null) {
                throw new ValidationException("El ID de la operación es requerido");
            }
            if (item.getCantidad() == null || item.getCantidad() < 1) {
                throw new ValidationException("La cantidad mínima es 1");
            }
            if (copiadas.putIfAbsent(item.getOperacionId(), item) != null) {
                throw new ValidationException("No se puede repetir la misma operación");
            }
        }

        Map<Long, ProductoOperacionModel> actuales = new HashMap<>();
        List<ProductoOperacionModel> sobrantes = new ArrayList<>();
        for (ProductoOperacionModel item : productoOperacionRepository.findByProductoIdOrderByOrdenAsc(productoIdValidado)) {
            Long operacionId = item.getOperacion().getId();
            if (copiadas.containsKey(operacionId) && !actuales.containsKey(operacionId)) {
                actuales.put(operacionId, item);
            } else {
                sobrantes.add(item);
            }
        }

        int actualizadas = 0;
        int agregadas = 0;
        int orden = 1;
        List<ProductoOperacionModel> guardar = new ArrayList<>();
        for (Map.Entry<Long, ProductoOperacionCreateDTO> entry : copiadas.entrySet()) {
            ProductoOperacionModel renglon = actuales.get(entry.getKey());
            ProductoOperacionCreateDTO valores = entry.getValue();
            if (renglon == null) {
                OperacionModel operacion = operacionRepository.findById(entry.getKey())
                        .orElseThrow(() -> new ResourceNotFoundException(
                                "Operación no encontrada con ID: " + entry.getKey()));
                renglon = ProductoOperacionModel.builder()
                        .producto(producto)
                        .operacion(operacion)
                        .observaciones(valores.getObservaciones())
                        .instruccionesTecnicas(valores.getInstruccionesTecnicas())
                        .indicacionesCorte(valores.getIndicacionesCorte())
                        .indicacionesDoblez(valores.getIndicacionesDoblez())
                        .criteriosCalidad(valores.getCriteriosCalidad())
                        .activo(true)
                        .build();
                agregadas++;
            } else {
                actualizadas++;
            }
            renglon.setCantidad(valores.getCantidad());
            renglon.setOrden(orden++);
            renglon.calcularTotales();
            guardar.add(renglon);
        }

        int quitadas = 0;
        if (dto.isReemplazar()) {
            if (!sobrantes.isEmpty()) {
                productoOperacionRepository.deleteAll(sobrantes);
                quitadas = sobrantes.size();
            }
        } else {
            for (ProductoOperacionModel resto : sobrantes) {
                resto.setOrden(orden++);
                guardar.add(resto);
            }
        }
        productoOperacionRepository.saveAll(guardar);
        log.info("Operaciones pegadas en producto {}: {} actualizadas, {} agregadas, {} quitadas",
                productoIdValidado, actualizadas, agregadas, quitadas);

        return PegarEstructuraResponseDTO.builder()
                .renglonesActualizados(actualizadas)
                .renglonesAgregados(agregadas)
                .renglonesQuitados(quitadas)
                .build();
    }

    @Transactional
    public void reordenarOperaciones(Long productoId, List<Long> operacionesIdsEnOrden) {
        Long productoIdValidado = validarProductoId(productoId);
        if (operacionesIdsEnOrden == null) {
            throw new ValidationException("Debe proporcionar el orden de las operaciones");
        }

        log.info("Reordenando operaciones del producto ID: {}", productoIdValidado);
        
        List<ProductoOperacionModel> operaciones = productoOperacionRepository
                .findByProductoIdOrderByOrdenAsc(productoIdValidado);

        java.util.Map<Long, ProductoOperacionModel> mapaOperaciones = operaciones.stream()
                .collect(java.util.stream.Collectors.toMap(
                    po -> po.getOperacion().getId(), 
                    po -> po
                ));

        for (int i = 0; i < operacionesIdsEnOrden.size(); i++) {
            Long operacionId = validarOperacionId(operacionesIdsEnOrden.get(i));
            ProductoOperacionModel po = mapaOperaciones.get(operacionId);
            if (po != null) {
                po.setOrden(i + 1);
            }
        }

        productoOperacionRepository.saveAll(operaciones);
        log.info("Operaciones reordenadas correctamente");
    }

    @Transactional(readOnly = true)
    public Double calcularCostoTotalOperaciones(Long productoId) {
        Long productoIdValidado = validarProductoId(productoId);

        return productoOperacionRepository.findByProductoIdOrderByOrdenAsc(productoIdValidado)
                .stream()
                .filter(po -> Boolean.TRUE.equals(po.getActivo()))
                .filter(po -> po.getOperacion() != null && Boolean.TRUE.equals(po.getOperacion().getActivo()))
                .mapToDouble(ProductoOperacionModel::getImporteActividadVigente)
                .sum();
    }

    private Long validarProductoId(Long productoId) {
        if (productoId == null) {
            throw new ValidationException("El ID del producto es requerido");
        }
        return productoId;
    }

    private Long validarOperacionId(Long operacionId) {
        if (operacionId == null) {
            throw new ValidationException("El ID de la operación es requerido");
        }
        return operacionId;
    }

    private ProductoOperacionResponseDTO mapToResponseDTO(ProductoOperacionModel po) {
        return ProductoOperacionResponseDTO.builder()
                .id(po.getId())
                .productoId(po.getProducto().getId())
                .productoSku(po.getProducto().getSku())
                .productoNombre(po.getProducto().getNombre())
                .operacionId(po.getOperacion().getId())
                .operacionCodigo(po.getOperacion().getCodigo())
                .operacionNombre(po.getOperacion().getNombre())
                .tiempoOperacion(po.getTiempoOperacionVigente())
                .costoMinutoOperacion(po.getCostoMinutoVigente())
                .centroTrabajoNombre(po.getOperacion().getCentroTrabajo() != null ? 
                    po.getOperacion().getCentroTrabajo().getNombre() : null)
                .areaTrabajoNombre(po.getOperacion().getCentroTrabajo() != null
                        && po.getOperacion().getCentroTrabajo().getAreaTrabajo() != null
                        ? po.getOperacion().getCentroTrabajo().getAreaTrabajo().getNombre() : null)
                .cantidad(po.getCantidad())
                .tiempoTotal(po.getTiempoTotalVigente())
                .importeActividad(po.getImporteActividadVigente())
                .orden(po.getOrden())
                .observaciones(po.getObservaciones())
                .instruccionesTecnicas(po.getInstruccionesTecnicas())
                .indicacionesCorte(po.getIndicacionesCorte())
                .indicacionesDoblez(po.getIndicacionesDoblez())
                .criteriosCalidad(po.getCriteriosCalidad())
                .activo(po.getActivo())
                .fechaRegistro(po.getFechaRegistro())
                .fechaActualizacion(po.getFechaActualizacion())
                .build();
    }

}
