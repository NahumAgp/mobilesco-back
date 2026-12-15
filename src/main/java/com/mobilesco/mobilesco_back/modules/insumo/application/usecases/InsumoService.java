package com.mobilesco.mobilesco_back.modules.insumo.application.usecases;

import java.util.List;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.time.LocalDateTime;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.mobilesco.mobilesco_back.dto.common.PageResponseDTO;
import com.mobilesco.mobilesco_back.modules.almacen.application.usecases.AlmacenService;
import com.mobilesco.mobilesco_back.modules.compra.domain.models.DetalleCompraModel;
import com.mobilesco.mobilesco_back.modules.compra.infrastructure.out.persistence.repositories.DetalleCompraRepository;
import com.mobilesco.mobilesco_back.modules.insumo.domain.enums.TipoInsumo;
import com.mobilesco.mobilesco_back.modules.insumo.infrastructure.in.api.dtos.InsumoCostoResponseDTO;
import com.mobilesco.mobilesco_back.modules.insumo.infrastructure.in.api.dtos.InsumoCreateDTO;
import com.mobilesco.mobilesco_back.modules.insumo.infrastructure.in.api.dtos.InsumoResponseDTO;
import com.mobilesco.mobilesco_back.modules.insumo.infrastructure.in.api.dtos.InsumoUpdateDTO;
import com.mobilesco.mobilesco_back.modules.kardex.application.usecases.KardexService;
import com.mobilesco.mobilesco_back.modules.kardex.infrastructure.out.persistence.repositories.KardexRepository;
import com.mobilesco.mobilesco_back.modules.producto.infrastructure.out.persistence.repositories.ProductoInsumoRepository;
import com.mobilesco.mobilesco_back.modules.salidainsumo.infrastructure.out.persistence.repositories.DetalleSalidaInsumoRepository;
import com.mobilesco.mobilesco_back.modules.shared.application.exceptions.ResourceNotFoundException;
import com.mobilesco.mobilesco_back.modules.shared.application.exceptions.ValidationException;
import com.mobilesco.mobilesco_back.modules.shared.infrastructure.excel.ExcelReportBuilder;
import com.mobilesco.mobilesco_back.modules.shared.infrastructure.sort.TypeSafeSorts;
import com.mobilesco.mobilesco_back.modules.insumo.domain.models.InsumoModel;
import com.mobilesco.mobilesco_back.modules.unidadmedida.domain.models.UnidadMedidaModel;
import com.mobilesco.mobilesco_back.modules.insumo.infrastructure.out.persistence.repositories.InsumoRepository;
import com.mobilesco.mobilesco_back.modules.unidadmedida.infrastructure.out.persistence.repositories.UnidadMedidaRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
@RequiredArgsConstructor
public class InsumoService {

    private static final int PAGE_SIZE = 10;
    private static final List<String> ROLES_GESTION_INSUMOS = List.of(
            "ROLE_ADMIN",
            "ROLE_SUPER_ADMIN",
            "ROLE_DIRECTOR_GENERAL",
            "ROLE_JEFE_ALMACEN",
            "ROLE_ALMACEN",
            "ROLE_SUBDIRECCION_ADMINISTRATIVA"
    );

    private final InsumoRepository insumoRepository;
    private final UnidadMedidaRepository unidadMedidaRepository;
    private final KardexService kardexService;
    private final DetalleCompraRepository detalleCompraRepository;
    private final ProductoInsumoRepository productoInsumoRepository;
    private final KardexRepository kardexRepository;
    private final DetalleSalidaInsumoRepository detalleSalidaInsumoRepository;
    private final StockMinimoNotificacionService stockMinimoNotificacionService;
    private final AlmacenService almacenService;

    /**
     * ACTUALIZAR un insumo existente
     */
    @Transactional
    public InsumoResponseDTO actualizar(Long id, InsumoUpdateDTO dto) {
        validarPermisoGestionInsumos();
        log.info("Actualizando insumo ID: {}", id);
        
        InsumoModel insumo = insumoRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new ResourceNotFoundException("Insumo no encontrado con id: " + id));
        Double stockMinimoAnterior = insumo.getStockMinimo();
        if (insumo.isConjunto()) throw new ValidationException("Edita el conjunto desde Conjuntos de insumos");

        // Validar nombre único (excepto si es el mismo)
        if (!insumo.getNombre().equalsIgnoreCase(dto.getNombre()) && 
                insumoRepository.existsByNombreIgnoreCase(dto.getNombre())) {
            throw new ValidationException("Ya existe un insumo con el nombre: " + dto.getNombre());
        }

        // Validar unidad de medida si cambió
        if (dto.getUnidadMedidaId() != null) {
            
            // 🔴 CORRECCIÓN 1: Obtener el ID como Long y comparar correctamente
            Long unidadActualId = insumo.getUnidadMedida().getId();
            
            // 🔴 CORRECCIÓN 2: Comparación correcta entre Long objetos
            if (!unidadActualId.equals(dto.getUnidadMedidaId())) {
                
                UnidadMedidaModel nuevaUnidad = unidadMedidaRepository.findById(dto.getUnidadMedidaId())
                        .orElseThrow(() -> new ResourceNotFoundException(
                            "Unidad de medida no encontrada con id: " + dto.getUnidadMedidaId()));
                
                if (!nuevaUnidad.getEstado()) {
                    throw new ValidationException("La unidad de medida está inactiva: " + nuevaUnidad.getNombre());
                }
                
                insumo.setUnidadMedida(nuevaUnidad);
            }
        }

        // El codigo queda administrado por el backend; si viene uno nuevo, se respeta.
        if (dto.getCodigo() != null && !dto.getCodigo().isBlank()) {
            insumo.setCodigo(dto.getCodigo().trim());
        }
        insumo.setNombre(dto.getNombre());
        insumo.setDescripcion(dto.getDescripcion());
        insumo.setTipoInsumo(dto.getTipoInsumo());
        if (dto.getAlmacenId() != null || insumo.getAlmacen() == null) {
            Long almacenActualId = insumo.getAlmacen() == null ? null : insumo.getAlmacen().getId();
            if (almacenActualId == null || !almacenActualId.equals(dto.getAlmacenId())) {
                insumo.setAlmacen(almacenService.resolverParaInsumo(dto.getAlmacenId()));
            }
        }
        insumo.setUbicacion(dto.getUbicacion());
        insumo.setFila(dto.getFila());
        insumo.setColumna(dto.getColumna());
        
        if (dto.getStockMinimo() != null) {
            validarStockNoNegativoFinito(dto.getStockMinimo(), "stock mínimo");
            insumo.setStockMinimo(dto.getStockMinimo());
        }
        
        if (dto.getActivo() != null) {
            insumo.setActivo(dto.getActivo());
        }

        InsumoModel updated = insumoRepository.save(insumo);
        stockMinimoNotificacionService.notificarSiCambioMinimoGeneraAlerta(updated, stockMinimoAnterior);
        log.info("Insumo actualizado: {}", updated.getNombre());
        
        return mapToResponseDTO(updated);
    }

    /**
     * CREAR un nuevo insumo
     */
  /**
 * CREAR un nuevo insumo
 */
@Transactional
public InsumoResponseDTO crear(InsumoCreateDTO dto) {
    validarPermisoGestionInsumos();
    log.info("Creando nuevo insumo: {}", dto.getNombre());
    
    // Validar nombre único
    if (insumoRepository.existsByNombreIgnoreCase(dto.getNombre())) {
        throw new ValidationException("Ya existe un insumo con el nombre: " + dto.getNombre());
    }

    // Validar que la unidad de medida exista y esté activa
    UnidadMedidaModel unidadMedida = unidadMedidaRepository.findById(dto.getUnidadMedidaId())
            .orElseThrow(() -> new ResourceNotFoundException("Unidad de medida no encontrada con id: " + dto.getUnidadMedidaId()));
    
    if (!unidadMedida.getEstado()) {
        throw new ValidationException("La unidad de medida está inactiva: " + unidadMedida.getNombre());
    }

    // 🔴 CORREGIDO: Manejo seguro de valores null
    Double stockMinimo = dto.getStockMinimo();
    if (stockMinimo == null) {
        stockMinimo = 0.0;  // Usar Double, no int
    }
    validarStockNoNegativoFinito(stockMinimo, "stock mínimo");

    Double stockActual = dto.getStockActual();
    if (stockActual == null) {
        stockActual = 0.0;
    }
    validarStockNoNegativoFinito(stockActual, "stock inicial");

    String codigoInicial = dto.getCodigo();
    if (codigoInicial == null || codigoInicial.isBlank()) {
        codigoInicial = generarCodigoTemporal();
    }

    // Crear entidad
    InsumoModel insumo = InsumoModel.builder()
            .codigo(codigoInicial.trim())
            .nombre(dto.getNombre())
            .descripcion(dto.getDescripcion())
            .tipoInsumo(dto.getTipoInsumo())
            .almacen(almacenService.resolverParaInsumo(dto.getAlmacenId()))
            .ubicacion(dto.getUbicacion())
            .fila(dto.getFila())
            .columna(dto.getColumna())
            .unidadMedida(unidadMedida)
            .stockMinimo(stockMinimo)  // ✅ Ya es Double, no hay unboxing
            .stockActual(stockActual)
            .activo(true)                // ✅ Boolean literal
            .build();

    InsumoModel saved = insumoRepository.save(insumo);
    saved.setCodigoBarras(generarCodigoBarras(saved.getId()));
    saved.setCodigo(saved.getCodigoBarras());
    saved = insumoRepository.save(saved);
    stockMinimoNotificacionService.notificarSiNuevoInsumoIniciaBajo(saved);

    if (saved.getStockActual() != null && saved.getStockActual() > 0) {
        kardexService.registrarAjuste(
                saved.getId(),
                0.0,
                saved.getStockActual(),
                "Stock inicial",
                obtenerUsuarioActual()
        );
    }

    log.info("Insumo creado con ID: {}", saved.getId());
    
    return mapToResponseDTO(saved);
}

    /**
     * OBTENER insumo por ID
     */
    @Transactional(readOnly = true)
    public InsumoResponseDTO obtenerPorId(Long id) {
        InsumoModel insumo = insumoRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Insumo no encontrado con id: " + id));
        return mapToResponseDTO(insumo);
    }

    /**
     * LISTAR todos los insumos
     */
    @Transactional(readOnly = true)
    public List<InsumoResponseDTO> listar() {
        return mapToResponseDTOList(
                insumoRepository.findAll(construirSortInsumos("nombre", "asc")));
    }

    @Transactional(readOnly = true)
    public PageResponseDTO<InsumoResponseDTO> listarPaginado(int page, Integer size, String sortBy, String direction) {
        return listarPaginado(page, size, sortBy, direction, null, null, null);
    }

    @Transactional(readOnly = true)
    public PageResponseDTO<InsumoResponseDTO> listarPaginado(int page, Integer size, String sortBy, String direction,
            String busqueda, Boolean activo, Boolean stockBajo) {
        return listarPaginado(page, size, sortBy, direction, busqueda, activo, stockBajo, null, null, null, null);
    }

    @Transactional(readOnly = true)
    public PageResponseDTO<InsumoResponseDTO> listarPaginado(int page, Integer size, String sortBy, String direction,
            String busqueda, Boolean activo, Boolean stockBajo, String tipoInsumo, Long unidadMedidaId,
            String ubicacion, Long almacenId) {
        int pageNumber = Math.max(page, 0);
        int pageSize = size == null || size <= 0 ? PAGE_SIZE : Math.min(size, 100);

        PageRequest pageable = PageRequest.of(
                pageNumber,
                pageSize,
                construirSortInsumos(sortBy, direction));
        String filtro = busqueda == null || busqueda.isBlank() ? null : busqueda.trim();
        String filtroTipo = tipoInsumo == null || tipoInsumo.isBlank() ? null : tipoInsumo.trim();
        String filtroUbicacion = ubicacion == null || ubicacion.isBlank() ? null : ubicacion.trim();
        Page<InsumoModel> result = filtro == null && activo == null && !Boolean.TRUE.equals(stockBajo)
                && filtroTipo == null && unidadMedidaId == null && filtroUbicacion == null && almacenId == null
                ? insumoRepository.findAll(pageable)
                : insumoRepository.buscarPaginado(
                        filtro,
                        activo,
                        Boolean.TRUE.equals(stockBajo),
                        filtroTipo,
                        unidadMedidaId,
                        filtroUbicacion,
                        almacenId,
                        pageable);

        return new PageResponseDTO<>(
                mapToResponseDTOList(result.getContent()),
                result.getNumber(),
                result.getSize(),
                result.getTotalElements(),
                result.getTotalPages()
        );
    }

    @Transactional(readOnly = true)
    public PageResponseDTO<InsumoCostoResponseDTO> listarCostosPaginado(
            int page,
            Integer size,
            String sortBy,
            String direction,
            String busqueda) {
        int pageNumber = Math.max(page, 0);
        int pageSize = size == null || size <= 0 ? PAGE_SIZE : Math.min(size, 100);
        PageRequest pageable = PageRequest.of(pageNumber, pageSize, construirSortInsumos(sortBy, direction));

        Page<InsumoModel> insumos = busqueda == null || busqueda.isBlank()
                ? insumoRepository.findAll(pageable)
                : insumoRepository.buscarCostos(busqueda.trim(), pageable);
        return new PageResponseDTO<>(
                mapToCostoResponseDTOList(insumos.getContent()),
                insumos.getNumber(),
                insumos.getSize(),
                insumos.getTotalElements(),
                insumos.getTotalPages()
        );
    }

    @Transactional
    public InsumoResponseDTO actualizarEstado(Long id, Boolean activo) {
        validarPermisoGestionInsumos();
        InsumoModel insumo = insumoRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Insumo no encontrado con id: " + id));

        insumo.setActivo(activo);
        return mapToResponseDTO(insumoRepository.save(insumo));
    }

    private Sort construirSortInsumos(String sortBy, String direction) {
        Sort.Direction sortDirection = "desc".equalsIgnoreCase(direction)
                ? Sort.Direction.DESC
                : Sort.Direction.ASC;

        if (sortBy == null || sortBy.isBlank()) {
            return TypeSafeSorts.ascWithId(InsumoModel.class, InsumoModel::getNombre, InsumoModel::getId);
        }

        String campoNormalizado = sortBy.trim().toLowerCase(Locale.ROOT);

        switch (campoNormalizado) {
            case "id":
                return sortDirection == Sort.Direction.DESC
                        ? TypeSafeSorts.descById(InsumoModel.class, InsumoModel::getId)
                        : TypeSafeSorts.ascById(InsumoModel.class, InsumoModel::getId);
            case "codigo":
                return sortDirection == Sort.Direction.DESC
                        ? TypeSafeSorts.descWithId(InsumoModel.class, InsumoModel::getCodigo, InsumoModel::getId)
                        : TypeSafeSorts.ascWithId(InsumoModel.class, InsumoModel::getCodigo, InsumoModel::getId);
            case "nombre":
                return sortDirection == Sort.Direction.DESC
                        ? TypeSafeSorts.descWithId(InsumoModel.class, InsumoModel::getNombre, InsumoModel::getId)
                        : TypeSafeSorts.ascWithId(InsumoModel.class, InsumoModel::getNombre, InsumoModel::getId);
            case "ubicacion":
                return sortDirection == Sort.Direction.DESC
                        ? TypeSafeSorts.descWithId(InsumoModel.class, InsumoModel::getUbicacion, InsumoModel::getId)
                        : TypeSafeSorts.ascWithId(InsumoModel.class, InsumoModel::getUbicacion, InsumoModel::getId);
            case "stockactual":
            case "stock_actual":
                return sortDirection == Sort.Direction.DESC
                        ? TypeSafeSorts.descWithId(InsumoModel.class, InsumoModel::getStockActual, InsumoModel::getId)
                        : TypeSafeSorts.ascWithId(InsumoModel.class, InsumoModel::getStockActual, InsumoModel::getId);
            case "stockminimo":
            case "stock_minimo":
                return sortDirection == Sort.Direction.DESC
                        ? TypeSafeSorts.descWithId(InsumoModel.class, InsumoModel::getStockMinimo, InsumoModel::getId)
                        : TypeSafeSorts.ascWithId(InsumoModel.class, InsumoModel::getStockMinimo, InsumoModel::getId);
            case "costocotizacion":
            case "costo_cotizar":
            case "costo_cotizacion":
                return sortDirection == Sort.Direction.DESC
                        ? TypeSafeSorts.descWithId(InsumoModel.class, InsumoModel::getCostoCotizacion, InsumoModel::getId)
                        : TypeSafeSorts.ascWithId(InsumoModel.class, InsumoModel::getCostoCotizacion, InsumoModel::getId);
            case "activo":
                return sortDirection == Sort.Direction.DESC
                        ? TypeSafeSorts.descWithId(InsumoModel.class, InsumoModel::getActivo, InsumoModel::getId)
                        : TypeSafeSorts.ascWithId(InsumoModel.class, InsumoModel::getActivo, InsumoModel::getId);
            case "fecharegistro":
            case "fecha_registro":
                return sortDirection == Sort.Direction.DESC
                        ? TypeSafeSorts.descWithId(InsumoModel.class, InsumoModel::getFechaRegistro, InsumoModel::getId)
                        : TypeSafeSorts.ascWithId(InsumoModel.class, InsumoModel::getFechaRegistro, InsumoModel::getId);
            default:
                return TypeSafeSorts.ascWithId(InsumoModel.class, InsumoModel::getNombre, InsumoModel::getId);
        }
    }

    @Transactional(readOnly = true)
    public byte[] generarReporteExcel(Boolean activo, Boolean stockBajo, String busqueda, String sortBy, String direction) {
        return generarReporteExcel(activo, stockBajo, busqueda, sortBy, direction, null, null, null, null);
    }

    public byte[] generarReporteExcel(Boolean activo, Boolean stockBajo, String busqueda, String sortBy, String direction,
            String tipoInsumo, Long unidadMedidaId, String ubicacion, Long almacenId) {
        List<InsumoResponseDTO> insumos = mapToResponseDTOList(
                insumoRepository.findAll(construirSortInsumos(sortBy, direction)));

        List<InsumoResponseDTO> filtrados = insumos.stream()
                .filter(insumo -> activo == null || Objects.equals(insumo.getActivo(), activo))
                .filter(insumo -> !Boolean.TRUE.equals(stockBajo) || esStockBajo(insumo))
                .filter(insumo -> coincideBusqueda(insumo, busqueda))
                .filter(insumo -> tipoInsumo == null || tipoInsumo.isBlank()
                        || tipoInsumo.equalsIgnoreCase(nvl(insumo.getTipoInsumo())))
                .filter(insumo -> unidadMedidaId == null || Objects.equals(insumo.getUnidadMedidaId(), unidadMedidaId))
                .filter(insumo -> almacenId == null || Objects.equals(insumo.getAlmacenId(), almacenId))
                .filter(insumo -> ubicacion == null || ubicacion.isBlank()
                        || nvl(insumo.getUbicacion()).toLowerCase().contains(ubicacion.trim().toLowerCase()))
                .collect(Collectors.toList());

        String[] headers = {
                "ID", "Codigo", "Codigo barras", "Nombre", "Descripcion", "Tipo de insumo", "Almacen",
                "Ubicacion", "Fila", "Columna", "Unidad", "Stock actual", "Stock minimo", "Costo cotizacion", "Estado", "Fecha registro"
        };

        return ExcelReportBuilder.generate(
                "Insumos",
                "Reporte de insumos",
                headers,
                filtrados.stream()
                        .map(insumo -> new Object[] {
                                insumo.getId() != null ? insumo.getId() : 0L,
                                nvl(insumo.getCodigo()),
                                nvl(insumo.getCodigoBarras()),
                                nvl(insumo.getNombre()),
                                nvl(insumo.getDescripcion()),
                                nvl(insumo.getTipoInsumo()),
                                nvl(insumo.getAlmacenNombre()),
                                nvl(insumo.getUbicacion()),
                                nvl(insumo.getFila()),
                                nvl(insumo.getColumna()),
                                nvl(insumo.getUnidadMedidaSimbolo()),
                                insumo.getStockActual() != null ? insumo.getStockActual() : 0.0,
                                insumo.getStockMinimo() != null ? insumo.getStockMinimo() : 0.0,
                                insumo.getCostoCotizacion() != null ? insumo.getCostoCotizacion() : 0.0,
                                Boolean.TRUE.equals(insumo.getActivo()) ? "Activo" : "Inactivo",
                                insumo.getFechaRegistro() != null ? insumo.getFechaRegistro().toString() : ""
                        })
                        .collect(Collectors.toList()));
    }

    private boolean coincideBusqueda(InsumoResponseDTO insumo, String busqueda) {
        if (busqueda == null || busqueda.isBlank()) {
            return true;
        }

        String termino = busqueda.trim().toLowerCase(Locale.ROOT);
        return Stream.of(
                        insumo.getId() != null ? String.valueOf(insumo.getId()) : null,
                        insumo.getCodigo(),
                        insumo.getCodigoBarras(),
                        insumo.getNombre(),
                        insumo.getDescripcion(),
                        insumo.getTipoInsumo(),
                        insumo.getUbicacion(),
                        insumo.getFila(),
                        insumo.getColumna(),
                        insumo.getUnidadMedidaNombre(),
                        insumo.getUnidadMedidaSimbolo(),
                        insumo.getCostoCotizacion() != null ? String.valueOf(insumo.getCostoCotizacion()) : null,
                        insumo.getActivo() != null ? (insumo.getActivo() ? "activo" : "inactivo") : null,
                        insumo.getFechaRegistro() != null ? insumo.getFechaRegistro().toString() : null)
                .filter(valor -> valor != null && !valor.isBlank())
                .map(valor -> valor.toLowerCase(Locale.ROOT))
                .anyMatch(valor -> valor.contains(termino));
    }

    private boolean esStockBajo(InsumoResponseDTO insumo) {
        return insumo.getStockMinimo() != null
                && insumo.getStockActual() != null
                && insumo.getStockActual() <= insumo.getStockMinimo();
    }

    private String nvl(String value) {
        return value == null ? "" : value;
    }

    private void validarPermisoGestionInsumos() {
        if (!puedeGestionarInsumos()) {
            throw new ValidationException("No tienes permisos para gestionar insumos");
        }
    }

    private boolean puedeGestionarInsumos() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()) {
            return false;
        }

        return authentication.getAuthorities().stream()
                .anyMatch(authority -> ROLES_GESTION_INSUMOS.contains(authority.getAuthority()));
    }

    private String generarCodigoBarras(Long id) {
        long valor = id == null ? 0L : Math.floorMod(id, 1_000_000_000L);
        String base = "750" + String.format("%09d", valor);
        return base + calcularDigitoVerificadorEan13(base);
    }

    private String generarCodigoTemporal() {
        return "INS-" + UUID.randomUUID().toString().replace("-", "").substring(0, 20).toUpperCase(Locale.ROOT);
    }

    private int calcularDigitoVerificadorEan13(String base12) {
        int suma = 0;

        for (int i = 0; i < base12.length(); i++) {
            int digito = Character.digit(base12.charAt(i), 10);
            suma += (i % 2 == 0) ? digito : digito * 3;
        }

        return (10 - (suma % 10)) % 10;
    }

    /**
     * LISTAR solo insumos activos
     */
    @Transactional(readOnly = true)
    public List<InsumoResponseDTO> listarActivos() {
        return mapToResponseDTOList(insumoRepository.findByActivoTrue());
    }

    /**
     * BUSCAR insumos por nombre
     */
    @Transactional(readOnly = true)
    public List<InsumoResponseDTO> buscar(String nombre) {
        return buscar(nombre, true);
    }

    @Transactional(readOnly = true)
    public List<InsumoResponseDTO> buscar(String busqueda, Boolean soloActivos) {
        String termino = busqueda != null ? busqueda.trim() : null;
        boolean tieneTermino = termino != null && !termino.isBlank();
        Boolean filtroActivo = soloActivos == null ? Boolean.TRUE : soloActivos;

        List<InsumoModel> insumos = tieneTermino
                ? insumoRepository.buscarPorTermino(termino, filtroActivo)
                : Boolean.TRUE.equals(filtroActivo)
                        ? insumoRepository.findByActivoTrue()
                        : insumoRepository.findAll();

        return mapToResponseDTOList(insumos);
    }

    /**
     * LISTAR por unidad de medida
     */
    @Transactional(readOnly = true)
    public List<InsumoResponseDTO> listarPorUnidadMedida(Long unidadMedidaId) {
        return mapToResponseDTOList(insumoRepository.findByUnidadMedidaId(unidadMedidaId));
    }

    /**
     * LISTAR insumos con stock bajo
     */
    @Transactional(readOnly = true)
    public List<InsumoResponseDTO> listarStockBajo() {
        return mapToResponseDTOList(insumoRepository.findWithStockBajo());
    }

    /**
     * AJUSTAR stock manualmente
     */
    @Transactional
    public InsumoResponseDTO ajustarStock(Long id, Double cantidad, String tipo, String motivo) {
        log.info("Ajustando stock - Insumo ID: {}, Cantidad: {}, Tipo: {}", id, cantidad, tipo);
        
        if (cantidad == null || !Double.isFinite(cantidad) || cantidad <= 0) {
            throw new ValidationException("La cantidad debe ser mayor a 0");
        }
        if (motivo == null || motivo.isBlank()) {
            throw new ValidationException("El motivo del ajuste es obligatorio");
        }
        String motivoNormalizado = motivo.trim();

        InsumoModel insumo = insumoRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new ResourceNotFoundException("Insumo no encontrado con id: " + id));

        insumo.exigirInsumoDirecto();
        double stockAnterior = insumo.getStockActual() != null ? insumo.getStockActual() : 0.0;
        validarStockNoNegativoFinito(stockAnterior, "stock actual");
        double stockNuevo;

        if ("ENTRADA".equalsIgnoreCase(tipo)) {
            stockNuevo = stockAnterior + cantidad;
            log.info("Entrada de stock. Nuevo stock: {}", stockNuevo);
            
        } else if ("SALIDA".equalsIgnoreCase(tipo)) {
            double stockApartado = insumo.getStockApartado() != null ? insumo.getStockApartado() : 0.0;
            validarStockNoNegativoFinito(stockApartado, "stock apartado");
            double stockDisponible = Math.max(0, stockAnterior - stockApartado);
            if (stockDisponible < cantidad) {
                throw new ValidationException(String.format(
                    "Existencia disponible insuficiente. Disponible: %.2f %s (apartado: %.2f), solicitado: %.2f %s",
                    stockDisponible,
                    insumo.getUnidadMedida().getSimbolo(),
                    stockApartado,
                    cantidad, 
                    insumo.getUnidadMedida().getSimbolo()));
            }
            stockNuevo = stockAnterior - cantidad;
            log.info("Salida de stock. Nuevo stock: {}", stockNuevo);
            
        } else {
            throw new ValidationException("Tipo debe ser 'ENTRADA' o 'SALIDA'");
        }
        
        validarStockNoNegativoFinito(stockNuevo, "stock resultante");
        insumo.setStockActual(stockNuevo);
        InsumoModel updated = insumoRepository.save(insumo);
        stockMinimoNotificacionService.notificarSiCruzaMinimo(updated, stockAnterior, stockNuevo);

        kardexService.registrarAjuste(
                updated.getId(),
                stockAnterior,
                stockNuevo,
                motivoNormalizado,
                obtenerUsuarioActual()
        );

        return mapToResponseDTO(updated);
    }

    /**
     * ELIMINAR definitivamente un insumo sin asociaciones
     */
    @Transactional
    public void eliminar(Long id) {
        validarPermisoGestionInsumos();
        log.info("Eliminando definitivamente insumo ID: {}", id);
        
        InsumoModel insumo = insumoRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Insumo no encontrado con id: " + id));

        if (!puedeEliminarDefinitivo(insumo.getId())) {
            throw new ValidationException("No se puede eliminar el insumo porque tiene compras, movimientos, salidas o productos asociados");
        }

        insumoRepository.delete(insumo);
        log.info("Insumo eliminado definitivamente");
    }

    /**
     * Mapear de Entity a ResponseDTO
     */
    private InsumoResponseDTO mapToResponseDTO(InsumoModel insumo) {
        return mapToResponseDTO(insumo, null, calcularClasificacionesAbc());
    }

    private InsumoResponseDTO mapToResponseDTO(
            InsumoModel insumo, InsumoMetadata metadata, Map<Long, String> clasificacionesAbc) {
        Long insumoId = insumo.getId();
        return InsumoResponseDTO.builder()
                .id(insumoId)
                .codigo(insumo.getCodigo())
                .codigoBarras(insumo.getCodigoBarras())
                .nombre(insumo.getNombre())
                .descripcion(insumo.getDescripcion())
                .tipoInsumo(insumo.getTipoInsumo())
                .almacenId(insumo.getAlmacen() == null ? null : insumo.getAlmacen().getId())
                .almacenNombre(insumo.getAlmacen() == null ? null : insumo.getAlmacen().getNombre())
                .ubicacion(insumo.getUbicacion())
                .fila(insumo.getFila())
                .columna(insumo.getColumna())   
                .unidadMedidaId(insumo.getUnidadMedida().getId())
                .unidadMedidaNombre(insumo.getUnidadMedida().getNombre())
                .unidadMedidaSimbolo(insumo.getUnidadMedida().getSimbolo())
                .stockActual(insumo.getStockActual())
                .stockApartado(insumo.getStockApartado() == null ? 0.0 : insumo.getStockApartado())
                .stockDisponible(Math.max(0,
                        (insumo.getStockActual() == null ? 0.0 : insumo.getStockActual())
                                - (insumo.getStockApartado() == null ? 0.0 : insumo.getStockApartado())))
                .stockMinimo(insumo.getStockMinimo())
                .ultimoCostoCompra(metadata == null
                        ? obtenerUltimoCostoCompra(insumoId)
                        : metadata.ultimosCostos().getOrDefault(insumoId, 0.0))
                .costoPromedio(metadata == null
                        ? kardexService.calcularCostoPromedio(insumoId)
                        : metadata.costosPromedio().getOrDefault(insumoId, 0.0))
                .costoCotizacion(insumo.getCostoCotizacion())
                .fechaCostoCotizacion(insumo.getFechaCostoCotizacion())
                .origenCostoCotizacion(origenCostoCotizacion(insumo))
                .costoPromedioCompras(insumo.getCostoPromedioCompras())
                .costoUltimaCompra(insumo.getCostoUltimaCompra())
                .clasificacionAbc(clasificacionesAbc.getOrDefault(insumoId, "C"))
                .puedeEliminar(metadata == null
                        ? puedeEliminarDefinitivo(insumoId)
                        : !metadata.insumosEnUso().contains(insumoId))
                .activo(insumo.getActivo())
                .fechaRegistro(insumo.getFechaRegistro())
                .fechaActualizacion(insumo.getFechaActualizacion())
                .build();
    }

    /** DESPIECE para conjuntos; COMPRAS o INICIAL para insumos directos; null si aun no hay costo. */
    private String origenCostoCotizacion(InsumoModel insumo) {
        if (insumo.isConjunto()) return "DESPIECE";
        return insumo.getCostoCotizacion() == null ? null : insumo.getOrigenCostoCotizacion();
    }

    /** Fija el precio de la ultima compra a mano; la siguiente compra recibida lo reemplaza. */
    @Transactional
    public InsumoCostoResponseDTO actualizarCostoCotizacion(Long id, Double costo) {
        InsumoModel insumo = insumoRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Insumo no encontrado con id: " + id));
        if (costo == null) throw new ValidationException("El costo es obligatorio");
        insumo.aplicarCostoManual(costo, LocalDateTime.now());
        return mapToCostoResponseDTO(insumoRepository.save(insumo));
    }

    private InsumoCostoResponseDTO mapToCostoResponseDTO(InsumoModel insumo) {
        return mapToCostoResponseDTO(insumo, null);
    }

    private InsumoCostoResponseDTO mapToCostoResponseDTO(InsumoModel insumo, InsumoMetadata metadata) {
        Long insumoId = insumo.getId();
        return InsumoCostoResponseDTO.builder()
                .id(insumoId)
                .codigo(insumo.getCodigo())
                .codigoBarras(insumo.getCodigoBarras())
                .nombre(insumo.getNombre())
                .unidadMedidaId(insumo.getUnidadMedida().getId())
                .unidadMedidaNombre(insumo.getUnidadMedida().getNombre())
                .unidadMedidaSimbolo(insumo.getUnidadMedida().getSimbolo())
                .ultimoCostoCompra(metadata == null
                        ? obtenerUltimoCostoCompra(insumoId)
                        : metadata.ultimosCostos().getOrDefault(insumoId, 0.0))
                .costoPromedio(metadata == null
                        ? kardexService.calcularCostoPromedio(insumoId)
                        : metadata.costosPromedio().getOrDefault(insumoId, 0.0))
                .costoCotizacion(insumo.getCostoCotizacion())
                .fechaCostoCotizacion(insumo.getFechaCostoCotizacion())
                .origenCostoCotizacion(origenCostoCotizacion(insumo))
                .costoPromedioCompras(insumo.getCostoPromedioCompras())
                .costoUltimaCompra(insumo.getCostoUltimaCompra())
                .activo(insumo.getActivo())
                .fechaActualizacion(insumo.getFechaActualizacion())
                .build();
    }

    private List<InsumoResponseDTO> mapToResponseDTOList(List<InsumoModel> insumos) {
        InsumoMetadata metadata = cargarMetadata(insumos, true);
        Map<Long, String> clasificacionesAbc = calcularClasificacionesAbc();
        return insumos.stream()
                .map(insumo -> mapToResponseDTO(insumo, metadata, clasificacionesAbc))
                .toList();
    }

    /**
     * Pareto 80/15/5 sobre costo unitario por existencia actual. La clasificacion
     * se calcula contra todo el catalogo activo para que no cambie entre paginas.
     */
    private Map<Long, String> calcularClasificacionesAbc() {
        List<InsumoModel> activos = insumoRepository.findByActivoTrue();
        if (activos == null || activos.isEmpty()) return Map.of();

        InsumoMetadata metadata = cargarMetadata(activos, false);
        record Valor(Long id, double importe) {}
        List<Valor> valores = activos.stream()
                .map(insumo -> {
                    double promedio = metadata.costosPromedio().getOrDefault(insumo.getId(), 0.0);
                    double ultimo = metadata.ultimosCostos().getOrDefault(insumo.getId(), 0.0);
                    double cotizacion = insumo.getCostoCotizacion() == null ? 0.0 : insumo.getCostoCotizacion();
                    double costo = promedio > 0 ? promedio : ultimo > 0 ? ultimo : Math.max(0, cotizacion);
                    double existencia = Math.max(0, insumo.getStockActual() == null ? 0 : insumo.getStockActual());
                    return new Valor(insumo.getId(), costo * existencia);
                })
                .sorted(Comparator.comparingDouble(Valor::importe).reversed().thenComparing(Valor::id))
                .toList();

        double total = valores.stream().mapToDouble(Valor::importe).sum();
        Map<Long, String> resultado = new LinkedHashMap<>();
        double acumulado = 0;
        for (Valor valor : valores) {
            double proporcionAnterior = total > 0 ? acumulado / total : 1;
            String clase = proporcionAnterior < 0.80 ? "A" : proporcionAnterior < 0.95 ? "B" : "C";
            resultado.put(valor.id(), clase);
            acumulado += valor.importe();
        }
        return resultado;
    }

    private List<InsumoCostoResponseDTO> mapToCostoResponseDTOList(List<InsumoModel> insumos) {
        InsumoMetadata metadata = cargarMetadata(insumos, false);
        return insumos.stream()
                .map(insumo -> mapToCostoResponseDTO(insumo, metadata))
                .toList();
    }

    private InsumoMetadata cargarMetadata(List<InsumoModel> insumos, boolean incluirUso) {
        if (insumos.isEmpty()) {
            return InsumoMetadata.empty();
        }

        List<Long> ids = insumos.stream().map(InsumoModel::getId).toList();
        Map<Long, Double> ultimosCostos = new HashMap<>();
        detalleCompraRepository.findUltimosCostosRecibidosByInsumos(ids).forEach(fila ->
                ultimosCostos.put(
                        ((Number) fila[0]).longValue(),
                        fila[1] == null ? 0.0 : ((Number) fila[1]).doubleValue()));

        Map<Long, Double> costosPromedio = new HashMap<>();
        kardexRepository.calcularCostosPromedio(ids).forEach(fila ->
                costosPromedio.put((Long) fila[0], fila[1] == null ? 0.0 : ((Number) fila[1]).doubleValue()));

        Set<Long> insumosEnUso = new HashSet<>();
        if (incluirUso) {
            insumosEnUso.addAll(detalleCompraRepository.findInsumoIdsConCompras(ids));
            insumosEnUso.addAll(productoInsumoRepository.findInsumoIdsConProductos(ids));
            insumosEnUso.addAll(kardexRepository.findInsumoIdsConMovimientos(ids));
            insumosEnUso.addAll(detalleSalidaInsumoRepository.findInsumoIdsConSalidas(ids));
        }

        return new InsumoMetadata(ultimosCostos, costosPromedio, insumosEnUso);
    }

    private record InsumoMetadata(
            Map<Long, Double> ultimosCostos,
            Map<Long, Double> costosPromedio,
            Set<Long> insumosEnUso) {

        private static InsumoMetadata empty() {
            return new InsumoMetadata(Map.of(), Map.of(), Set.of());
        }
    }

    private Double obtenerUltimoCostoCompra(Long insumoId) {
        List<DetalleCompraModel> ultimasCompras = detalleCompraRepository
                .findUltimasComprasRecibidasByInsumo(insumoId, PageRequest.of(0, 1));

        if (ultimasCompras.isEmpty()) {
            return 0.0;
        }

        Double costo = ultimasCompras.get(0).getCostoPorUnidadConsumo();
        return costo != null ? costo : 0.0;
    }

    private String obtenerUsuarioActual() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null) {
            return "system";
        }

        return authentication.getName();
    }

    private void validarStockNoNegativoFinito(Double valor, String campo) {
        if (valor == null || !Double.isFinite(valor) || valor < 0) {
            throw new ValidationException("El " + campo + " debe ser un número no negativo y finito");
        }
    }

    private boolean puedeEliminarDefinitivo(Long insumoId) {
        return !insumoRepository.esComponente(insumoId)
                && !detalleCompraRepository.existsByInsumoId(insumoId)
                && !productoInsumoRepository.existsByInsumoId(insumoId)
                && !kardexRepository.existsByInsumoId(insumoId)
                && !detalleSalidaInsumoRepository.existsByInsumoId(insumoId);
    }

    @Transactional(readOnly = true)
    public TipoInsumo[] getTodosLosTipos() {
        return TipoInsumo.values();
    }
}
