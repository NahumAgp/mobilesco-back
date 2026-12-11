/*
 * PATH (direccion): mobilesco-back/src/main/java/com/mobilesco/mobilesco_back/modules/modelo/application/usecases/ModeloService.java
 * AUTOR: Nahum Aguilar
 * NOMBRE DE LA CLASE: ModeloService
 * CONTEXTO: Servicio de aplicacion del modulo Modelo.
 * NOTAS: Orquesta reglas de negocio, filtros y gestion de imagenes.
 */
package com.mobilesco.mobilesco_back.modules.modelo.application.usecases;

import java.io.IOException;
import tools.jackson.core.JacksonException;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import com.mobilesco.mobilesco_back.dto.common.PageResponseDTO;
import com.mobilesco.mobilesco_back.modules.shared.application.exceptions.BadRequestException;
import com.mobilesco.mobilesco_back.modules.shared.application.exceptions.NotFoundException;
import com.mobilesco.mobilesco_back.modules.shared.infrastructure.excel.ExcelReportBuilder;
import com.mobilesco.mobilesco_back.modules.shared.application.codes.CatalogCodeGenerator;
import com.mobilesco.mobilesco_back.modules.shared.infrastructure.sort.TypeSafeSorts;
import com.mobilesco.mobilesco_back.modules.familia.domain.models.FamiliaModel;
import com.mobilesco.mobilesco_back.modules.familia.infrastructure.out.persistence.repositories.FamiliaRepository;
import com.mobilesco.mobilesco_back.modules.material.domain.models.MaterialModel;
import com.mobilesco.mobilesco_back.modules.material.infrastructure.in.api.dtos.MaterialResponseDTO;
import com.mobilesco.mobilesco_back.modules.material.infrastructure.out.persistence.repositories.MaterialRepository;
import com.mobilesco.mobilesco_back.modules.modelo.domain.models.ModeloModel;
import com.mobilesco.mobilesco_back.modules.modelo.infrastructure.in.api.dtos.ModeloCreateDTO;
import com.mobilesco.mobilesco_back.modules.modelo.infrastructure.in.api.dtos.ModeloCategoriaDTO;
import com.mobilesco.mobilesco_back.modules.modelo.infrastructure.in.api.dtos.ModeloInsumoDTO;
import com.mobilesco.mobilesco_back.modules.modelo.infrastructure.in.api.dtos.ModeloMedidasDTO;
import com.mobilesco.mobilesco_back.modules.modelo.infrastructure.in.api.dtos.ModeloOperacionDTO;
import com.mobilesco.mobilesco_back.modules.modelo.infrastructure.in.api.dtos.ModeloResponseDTO;
import com.mobilesco.mobilesco_back.modules.modelo.infrastructure.in.api.dtos.ModeloUpdateDTO;
import com.mobilesco.mobilesco_back.modules.modelo.infrastructure.in.api.dtos.SincronizacionInsumosVariantesResponseDTO;
import com.mobilesco.mobilesco_back.modules.modelo.infrastructure.in.api.dtos.SincronizacionMedidasVariantesResponseDTO;
import com.mobilesco.mobilesco_back.modules.modelo.infrastructure.in.api.dtos.SincronizacionOperacionesVariantesResponseDTO;
import com.mobilesco.mobilesco_back.modules.modelo.infrastructure.out.persistence.repositories.ModeloRepository;
import com.mobilesco.mobilesco_back.modules.subfamilia.domain.models.SubfamiliaModel;
import com.mobilesco.mobilesco_back.modules.subfamilia.infrastructure.out.persistence.repositories.SubfamiliaRepository;
import com.mobilesco.mobilesco_back.modules.insumo.domain.models.InsumoModel;
import com.mobilesco.mobilesco_back.modules.insumo.infrastructure.out.persistence.repositories.InsumoRepository;
import com.mobilesco.mobilesco_back.modules.operacion.domain.models.OperacionModel;
import com.mobilesco.mobilesco_back.modules.operacion.infrastructure.out.persistence.repositories.OperacionRepository;
import com.mobilesco.mobilesco_back.modules.categoria.infrastructure.out.persistence.repositories.CategoriaRepository;
import com.mobilesco.mobilesco_back.modules.nivel.domain.models.NivelInsumoModel;
import com.mobilesco.mobilesco_back.modules.nivel.domain.models.NivelModel;
import com.mobilesco.mobilesco_back.modules.nivel.domain.models.NivelOperacionModel;
import com.mobilesco.mobilesco_back.modules.nivel.infrastructure.out.persistence.repositories.NivelInsumoRepository;
import com.mobilesco.mobilesco_back.modules.nivel.infrastructure.out.persistence.repositories.NivelOperacionRepository;
import com.mobilesco.mobilesco_back.modules.nivel.infrastructure.out.persistence.repositories.NivelRepository;
import com.mobilesco.mobilesco_back.modules.producto.domain.models.ProductoInsumoModel;
import com.mobilesco.mobilesco_back.modules.producto.domain.models.ProductoModel;
import com.mobilesco.mobilesco_back.modules.producto.domain.models.ProductoOperacionModel;
import com.mobilesco.mobilesco_back.modules.producto.infrastructure.out.persistence.repositories.ProductoInsumoRepository;
import com.mobilesco.mobilesco_back.modules.producto.infrastructure.out.persistence.repositories.ProductoOperacionRepository;
import com.mobilesco.mobilesco_back.modules.producto.infrastructure.out.persistence.repositories.ProductoRepository;
import com.mobilesco.mobilesco_back.modules.producto.application.usecases.ProductoPlantillaModeloService;
import com.mobilesco.mobilesco_back.modules.producto.application.usecases.ProductoService;
import com.mobilesco.mobilesco_back.modules.imagen.application.usecases.AlmacenamientoImagenesService;

@Service
public class ModeloService {

    private static final int PAGE_SIZE = 10;
    private static final String OBSERVACION_HEREDADO_CATEGORIA = "Heredado de la categoria del modelo";
    private static final ObjectMapper COSTO_JSON = new ObjectMapper();

    private record PlantillaInsumoKey(Long materialId, Long insumoId) {
    }

    private record SincronizacionInsumosConteo(
            int productosActualizados,
            int insumosAgregados,
            int insumosActualizados,
            int insumosEliminados) {
    }

    private record SincronizacionOperacionesConteo(
            int productosActualizados,
            int operacionesAgregadas,
            int operacionesActualizadas,
            int operacionesEliminadas) {
    }

    private final ModeloRepository modeloRepository;
    private final FamiliaRepository familiaRepository;
    private final MaterialRepository materialRepository;
    private final SubfamiliaRepository subfamiliaRepository;
    private final ProductoRepository productoRepository;
    private final NivelRepository nivelRepository;
    private final CategoriaRepository categoriaRepository;
    private final AlmacenamientoImagenesService almacenamientoImagenesService;
    private final InsumoRepository insumoRepository;
    private final OperacionRepository operacionRepository;
    private final NivelInsumoRepository nivelInsumoRepository;
    private final NivelOperacionRepository nivelOperacionRepository;
    private final ProductoInsumoRepository productoInsumoRepository;
    private final ProductoOperacionRepository productoOperacionRepository;
    private final ProductoPlantillaModeloService productoPlantillaModeloService;

    public ModeloService(ModeloRepository modeloRepository,
                         FamiliaRepository familiaRepository,
                         MaterialRepository materialRepository,
                         SubfamiliaRepository subfamiliaRepository,
                         ProductoRepository productoRepository,
                         NivelRepository nivelRepository,
                         CategoriaRepository categoriaRepository,
                         AlmacenamientoImagenesService almacenamientoImagenesService,
                         InsumoRepository insumoRepository,
                         OperacionRepository operacionRepository,
                         NivelInsumoRepository nivelInsumoRepository,
                         NivelOperacionRepository nivelOperacionRepository,
                         ProductoInsumoRepository productoInsumoRepository,
                         ProductoOperacionRepository productoOperacionRepository,
                         ProductoPlantillaModeloService productoPlantillaModeloService) {
        this.modeloRepository = modeloRepository;
        this.familiaRepository = familiaRepository;
        this.materialRepository = materialRepository;
        this.subfamiliaRepository = subfamiliaRepository;
        this.productoRepository = productoRepository;
        this.nivelRepository = nivelRepository;
        this.categoriaRepository = categoriaRepository;
        this.almacenamientoImagenesService = almacenamientoImagenesService;
        this.insumoRepository = insumoRepository;
        this.operacionRepository = operacionRepository;
        this.nivelInsumoRepository = nivelInsumoRepository;
        this.nivelOperacionRepository = nivelOperacionRepository;
        this.productoInsumoRepository = productoInsumoRepository;
        this.productoOperacionRepository = productoOperacionRepository;
        this.productoPlantillaModeloService = productoPlantillaModeloService;
    }

    private ModeloResponseDTO mapToResponseDTO(ModeloModel modelo) {
        ModeloResponseDTO dto = new ModeloResponseDTO();
        dto.setId(modelo.getId());
        dto.setCodigo(modelo.getCodigo());
        dto.setNombre(modelo.getNombre());
        dto.setDescripcion(modelo.getDescripcion());
        dto.setDescripcionCorta(modelo.getDescripcionCorta());
        dto.setUrlImagen(modelo.getUrlImagen());
        dto.setActivo(modelo.getActivo());
        dto.setCostoInicialPendiente(modelo.getCostoInicialPendiente());
        dto.setCreatedAt(modelo.getCreatedAt());
        dto.setUpdatedAt(modelo.getUpdatedAt());

        if (modelo.getFamilia() != null) {
            dto.setFamiliaId(modelo.getFamilia().getId());
            dto.setFamiliaNombre(modelo.getFamilia().getNombre());
            if (modelo.getFamilia().getLinea() != null) {
                dto.setLineaId(modelo.getFamilia().getLinea().getId());
                dto.setLineaNombre(modelo.getFamilia().getLinea().getNombre());
            }
        }
        if (modelo.getSubfamilia() != null) {
            dto.setSubfamiliaId(modelo.getSubfamilia().getId());
            dto.setSubfamiliaNombre(modelo.getSubfamilia().getNombre());
            dto.setSubfamiliaCodigo(modelo.getSubfamilia().getCodigo());
        }
        dto.setCategorias(nivelRepository.findByModeloIdOrderByCodigoAsc(modelo.getId()).stream()
                .map(this::mapCategoria)
                .toList());
        dto.setMateriales(resolverMaterialesDelModelo(modelo).stream()
                .sorted((izq, der) -> {
                    String nombreIzq = izq.getNombre() == null ? "" : izq.getNombre().toLowerCase(Locale.ROOT);
                    String nombreDer = der.getNombre() == null ? "" : der.getNombre().toLowerCase(Locale.ROOT);
                    int comparacion = nombreIzq.compareTo(nombreDer);
                    if (comparacion != 0) {
                        return comparacion;
                    }
                    long idIzq = izq.getId() == null ? 0L : izq.getId();
                    long idDer = der.getId() == null ? 0L : der.getId();
                    return Long.compare(idIzq, idDer);
                })
                .map(this::mapMaterial)
                .toList());
        dto.setInsumos(List.of());
        dto.setOperaciones(List.of());

        return dto;
    }

    private List<MaterialModel> resolverMaterialesDelModelo(ModeloModel modelo) {
        Map<Long, MaterialModel> materiales = new LinkedHashMap<>();
        modelo.getMateriales().forEach(material -> {
            if (material != null && material.getId() != null) {
                materiales.put(material.getId(), material);
            }
        });

        if (modelo.getId() != null) {
            productoRepository.findMaterialesByModeloId(modelo.getId()).forEach(material -> {
                if (material != null && material.getId() != null) {
                    materiales.putIfAbsent(material.getId(), material);
                }
            });
        }

        return List.copyOf(materiales.values());
    }

    private List<ModeloResponseDTO> mapToResponseDTOList(List<ModeloModel> modelos) {
        return modelos.stream()
                .map(this::mapToResponseDTO)
                .collect(Collectors.toList());
    }

    private Sort construirSortModelos(String sortBy, String direction) {
        Sort.Direction sortDirection = "desc".equalsIgnoreCase(direction)
                ? Sort.Direction.DESC
                : Sort.Direction.ASC;

        if (sortBy == null || sortBy.isBlank()) {
            return TypeSafeSorts.ascWithId(ModeloModel.class, ModeloModel::getNombre, ModeloModel::getId);
        }

        String campoNormalizado = sortBy.trim().toLowerCase(Locale.ROOT);

        return switch (campoNormalizado) {
            case "id" -> sortDirection == Sort.Direction.DESC
                    ? TypeSafeSorts.descById(ModeloModel.class, ModeloModel::getId)
                    : TypeSafeSorts.ascById(ModeloModel.class, ModeloModel::getId);
            case "codigo" -> sortDirection == Sort.Direction.DESC
                    ? TypeSafeSorts.descWithId(ModeloModel.class, ModeloModel::getCodigo, ModeloModel::getId)
                    : TypeSafeSorts.ascWithId(ModeloModel.class, ModeloModel::getCodigo, ModeloModel::getId);
            case "nombre" -> sortDirection == Sort.Direction.DESC
                    ? TypeSafeSorts.descWithId(ModeloModel.class, ModeloModel::getNombre, ModeloModel::getId)
                    : TypeSafeSorts.ascWithId(ModeloModel.class, ModeloModel::getNombre, ModeloModel::getId);
            case "descripcion" -> sortDirection == Sort.Direction.DESC
                    ? TypeSafeSorts.descWithId(ModeloModel.class, ModeloModel::getDescripcion, ModeloModel::getId)
                    : TypeSafeSorts.ascWithId(ModeloModel.class, ModeloModel::getDescripcion, ModeloModel::getId);
            case "activo" -> sortDirection == Sort.Direction.DESC
                    ? TypeSafeSorts.descWithId(ModeloModel.class, ModeloModel::getActivo, ModeloModel::getId)
                    : TypeSafeSorts.ascWithId(ModeloModel.class, ModeloModel::getActivo, ModeloModel::getId);
            case "createdat", "created_at" -> sortDirection == Sort.Direction.DESC
                    ? TypeSafeSorts.descWithId(ModeloModel.class, ModeloModel::getCreatedAt, ModeloModel::getId)
                    : TypeSafeSorts.ascWithId(ModeloModel.class, ModeloModel::getCreatedAt, ModeloModel::getId);
            case "updatedat", "updated_at" -> sortDirection == Sort.Direction.DESC
                    ? TypeSafeSorts.descWithId(ModeloModel.class, ModeloModel::getUpdatedAt, ModeloModel::getId)
                    : TypeSafeSorts.ascWithId(ModeloModel.class, ModeloModel::getUpdatedAt, ModeloModel::getId);
            case "familia", "familianombre" -> sortDirection == Sort.Direction.DESC
                    ? TypeSafeSorts.descNestedWithId(ModeloModel.class, ModeloModel::getFamilia, FamiliaModel::getNombre, ModeloModel::getId)
                    : TypeSafeSorts.ascNestedWithId(ModeloModel.class, ModeloModel::getFamilia, FamiliaModel::getNombre, ModeloModel::getId);
            default -> TypeSafeSorts.ascWithId(ModeloModel.class, ModeloModel::getNombre, ModeloModel::getId);
        };
    }

    @Transactional
    public synchronized ModeloResponseDTO crear(ModeloCreateDTO dto) {
        FamiliaModel familia = familiaRepository.findById(dto.getFamiliaId())
                .orElseThrow(() -> new NotFoundException("Familia no encontrada con ID: " + dto.getFamiliaId()));
        SubfamiliaModel subfamilia = resolverSubfamilia(dto.getSubfamiliaId(), familia);
        String nombre = dto.getNombre().trim();
        boolean nombreDuplicado = existeNombreEnClasificacion(familia.getId(), subfamilia, nombre, null);
        if (nombreDuplicado) {
            throw new BadRequestException("Ya existe un modelo con el nombre: " + nombre + " en la clasificación seleccionada");
        }

        ModeloModel modelo = new ModeloModel();
        modelo.setCodigo(sugerirCodigo(nombre, familia.getId(), dto.getSubfamiliaId()));
        modelo.setNombre(nombre);
        modelo.setDescripcion(dto.getDescripcion());
        modelo.setDescripcionCorta(dto.getDescripcionCorta());
        modelo.setUrlImagen(dto.getUrlImagen());
        modelo.setActivo(dto.getActivo() != null ? dto.getActivo() : true);
        modelo.setCostoInicialPendiente(Boolean.TRUE.equals(dto.getCostoInicialPendiente()));
        modelo.setFamilia(familia);
        modelo.setSubfamilia(subfamilia);

        ModeloModel guardado = modeloRepository.save(modelo);
        sincronizarMateriales(guardado, dto.getMateriales());
        sincronizarCategorias(guardado, dto.getCategorias());
        limpiarPlantillaGlobal(guardado);
        guardado = modeloRepository.save(guardado);
        return mapToResponseDTO(guardado);
    }

    public String sugerirCodigo(String nombre) {
        return CatalogCodeGenerator.generate(nombre, modeloRepository.findAll().stream()
                .map(ModeloModel::getCodigo)
                .toList());
    }

    public String sugerirCodigo(String nombre, Long familiaId) {
        return sugerirCodigo(nombre, familiaId, null);
    }

    public String sugerirCodigo(String nombre, Long familiaId, Long subfamiliaId) {
        if (familiaId == null) {
            return sugerirCodigo(nombre);
        }
        if (!familiaRepository.existsById(familiaId)) {
            throw new NotFoundException("Familia no encontrada con ID: " + familiaId);
        }
        List<ModeloModel> modelos = subfamiliaId != null
                ? modeloRepository.findBySubfamiliaId(subfamiliaId)
                : modeloRepository.findByFamiliaIdAndSubfamiliaIsNull(familiaId);
        return CatalogCodeGenerator.generate(nombre, modelos.stream()
                .map(ModeloModel::getCodigo)
                .toList());
    }

    @Transactional(readOnly = true)
    public List<ModeloResponseDTO> obtenerTodos() {
        return mapToResponseDTOList(modeloRepository.findAll());
    }

    @Transactional(readOnly = true)
    public List<ModeloResponseDTO> obtenerActivos() {
        return mapToResponseDTOList(modeloRepository.findByActivo(true));
    }

    @Transactional(readOnly = true)
    public byte[] generarReporteExcel(Boolean activo, String busqueda, String familia, Long familiaId, Long lineaId, String sortBy, String direction) {
        List<ModeloResponseDTO> modelos = mapToResponseDTOList(
                modeloRepository.findAll(construirSortModelos(sortBy, direction)));

        String familiaNormalizada = familia == null ? "" : familia.trim().toLowerCase(Locale.ROOT);
        List<ModeloResponseDTO> filtrados = modelos.stream()
                .filter(modelo -> activo == null || Objects.equals(modelo.getActivo(), activo))
                .filter(modelo -> familiaId == null || Objects.equals(modelo.getFamiliaId(), familiaId))
                .filter(modelo -> lineaId == null || Objects.equals(modelo.getLineaId(), lineaId))
                .filter(modelo -> familiaNormalizada.isBlank()
                        || Stream.of(modelo.getLineaNombre(), modelo.getFamiliaNombre(), modelo.getSubfamiliaNombre())
                        .filter(valor -> valor != null && !valor.isBlank())
                        .map(valor -> valor.toLowerCase(Locale.ROOT))
                        .anyMatch(valor -> valor.contains(familiaNormalizada)))
                .filter(modelo -> coincideBusqueda(modelo, busqueda))
                .collect(Collectors.toList());

        String[] headers = {
                "ID", "Codigo", "Nombre", "Descripcion", "Familia", "Estado", "Creado", "Actualizado"
        };

        return ExcelReportBuilder.generate(
                "Modelos",
                "Reporte de modelos",
                headers,
                filtrados.stream()
                        .map(modelo -> new Object[] {
                                modelo.getId() != null ? modelo.getId() : 0L,
                                nvl(modelo.getCodigo()),
                                nvl(modelo.getNombre()),
                                nvl(modelo.getDescripcion()),
                                nvl(modelo.getFamiliaNombre()),
                                Boolean.TRUE.equals(modelo.getActivo()) ? "Activo" : "Inactivo",
                                modelo.getCreatedAt() != null ? modelo.getCreatedAt().toString() : "",
                                modelo.getUpdatedAt() != null ? modelo.getUpdatedAt().toString() : ""
                        })
                        .collect(Collectors.toList()));
    }

    @Transactional(readOnly = true)
    public PageResponseDTO<ModeloResponseDTO> obtenerPaginado(
            int page,
            String sortBy,
            String direction,
            Boolean activo,
            String busqueda,
            Long familiaId,
            Long lineaId) {
        int pageNumber = Math.max(page, 0);
        PageRequest pageable = PageRequest.of(pageNumber, PAGE_SIZE, construirSortModelos(sortBy, direction));

        Page<ModeloResponseDTO> result = modeloRepository
                .buscarPaginado(activo, normalizarBusqueda(busqueda), familiaId, lineaId, pageable)
                .map(this::mapToResponseDTO);

        return new PageResponseDTO<>(
                result.getContent(),
                result.getNumber(),
                result.getSize(),
                result.getTotalElements(),
                result.getTotalPages()
        );
    }

    private String normalizarBusqueda(String busqueda) {
        return busqueda == null || busqueda.isBlank() ? null : busqueda.trim();
    }

    /** Agrega al modelo los materiales que usan sus variantes, sin quitar los que ya tenía. */
    @Transactional
    public void agregarMateriales(Long modeloId, java.util.Collection<Long> materialIds) {
        if (materialIds == null || materialIds.isEmpty()) {
            return;
        }
        ModeloModel modelo = modeloRepository.findById(modeloId)
                .orElseThrow(() -> new NotFoundException("Modelo no encontrado con ID: " + modeloId));
        Set<Long> actuales = modelo.getMateriales().stream().map(MaterialModel::getId).collect(Collectors.toSet());
        boolean cambio = false;
        for (Long materialId : new LinkedHashSet<>(materialIds)) {
            if (materialId == null || actuales.contains(materialId)) {
                continue;
            }
            modelo.getMateriales().add(materialRepository.findById(materialId)
                    .orElseThrow(() -> new NotFoundException("Material no encontrado con ID: " + materialId)));
            cambio = true;
        }
        if (cambio) {
            modeloRepository.save(modelo);
        }
    }

    @Transactional(readOnly = true)
    public ModeloResponseDTO obtenerPorId(Long id) {
        ModeloModel modelo = modeloRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Modelo no encontrado con ID: " + id));
        return mapToResponseDTO(modelo);
    }

    @Transactional(readOnly = true)
    public List<ModeloResponseDTO> obtenerPorFamilia(Long familiaId) {
        if (!familiaRepository.existsById(familiaId)) {
            throw new NotFoundException("Familia no encontrada con ID: " + familiaId);
        }
        return mapToResponseDTOList(modeloRepository.findByFamiliaId(familiaId));
    }

    @Transactional(readOnly = true)
    public List<ModeloResponseDTO> buscarConFiltros(String codigo, String nombre, Long familiaId) {
        return mapToResponseDTOList(modeloRepository.buscarConFiltros(codigo, nombre, familiaId));
    }

    private boolean coincideBusqueda(ModeloResponseDTO modelo, String busqueda) {
        if (busqueda == null || busqueda.isBlank()) {
            return true;
        }

        String termino = busqueda.trim().toLowerCase(Locale.ROOT);
        return Stream.of(
                        modelo.getId() != null ? String.valueOf(modelo.getId()) : null,
                        modelo.getCodigo(),
                        modelo.getNombre(),
                        modelo.getDescripcion(),
                        modelo.getLineaNombre(),
                        modelo.getFamiliaNombre(),
                        modelo.getSubfamiliaNombre(),
                        modelo.getFamiliaId() != null ? String.valueOf(modelo.getFamiliaId()) : null,
                        modelo.getActivo() != null ? (modelo.getActivo() ? "activo" : "inactivo") : null,
                        modelo.getCreatedAt() != null ? modelo.getCreatedAt().toString() : null,
                        modelo.getUpdatedAt() != null ? modelo.getUpdatedAt().toString() : null)
                .filter(valor -> valor != null && !valor.isBlank())
                .map(valor -> valor.toLowerCase(Locale.ROOT))
                .anyMatch(valor -> valor.contains(termino));
    }

    private String nvl(String value) {
        return value == null ? "" : value;
    }

    @Transactional
    public ModeloResponseDTO actualizar(Long id, ModeloUpdateDTO dto) {

        ModeloModel existente = modeloRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Modelo no encontrado con ID: " + id));

        FamiliaModel familiaDestino = dto.getFamiliaId() != null
                ? familiaRepository.findById(dto.getFamiliaId())
                        .orElseThrow(() -> new NotFoundException("Familia no encontrada con ID: " + dto.getFamiliaId()))
                : existente.getFamilia();
        if (familiaDestino == null || familiaDestino.getId() == null) {
            throw new BadRequestException("El modelo debe estar asociado a una familia");
        }
        String codigoDestino = dto.getCodigo() != null ? dto.getCodigo().trim() : existente.getCodigo();
        String nombreDestino = dto.getNombre() != null ? dto.getNombre().trim() : existente.getNombre();

        SubfamiliaModel subfamiliaDestino = dto.getSubfamiliaId() != null
                ? resolverSubfamilia(dto.getSubfamiliaId(), familiaDestino)
                : existente.getSubfamilia();
        if (subfamiliaDestino != null && !Objects.equals(subfamiliaDestino.getFamilia().getId(), familiaDestino.getId())) {
            subfamiliaDestino = null;
        }

        boolean codigoDuplicado = existeCodigoEnClasificacion(
                familiaDestino.getId(), subfamiliaDestino, codigoDestino, id);
        if (codigoDuplicado) {
            throw new BadRequestException("Ya existe un modelo con el codigo: " + codigoDestino + " en la clasificación seleccionada");
        }

        boolean nombreDuplicadoActualizacion = existeNombreEnClasificacion(
                familiaDestino.getId(), subfamiliaDestino, nombreDestino, id);
        if (nombreDuplicadoActualizacion) {
            throw new BadRequestException("Ya existe un modelo con el nombre: " + nombreDestino + " en la clasificación seleccionada");
        }

        existente.setCodigo(codigoDestino);
        existente.setNombre(nombreDestino);

        if (dto.getDescripcion() != null) {
            existente.setDescripcion(dto.getDescripcion());
        }

        if (dto.getDescripcionCorta() != null) {
            existente.setDescripcionCorta(dto.getDescripcionCorta());
        }

        if (dto.getUrlImagen() != null) {
            existente.setUrlImagen(dto.getUrlImagen());
        }

        existente.setFamilia(familiaDestino);
        existente.setSubfamilia(subfamiliaDestino);

        if (dto.getActivo() != null) {
            existente.setActivo(dto.getActivo());
        }
        if (dto.getCostoInicialPendiente() != null) {
            existente.setCostoInicialPendiente(dto.getCostoInicialPendiente());
        }

        ModeloModel actualizado = modeloRepository.save(existente);
        if (dto.getMateriales() != null) {
            sincronizarMateriales(actualizado, dto.getMateriales());
        }
        if (dto.getCategorias() != null) {
            sincronizarCategorias(actualizado, dto.getCategorias());
        }
        limpiarPlantillaGlobal(actualizado);
        actualizado = modeloRepository.save(actualizado);
        productoPlantillaModeloService.propagarAdiciones(actualizado);
        return mapToResponseDTO(actualizado);
    }

    public ModeloResponseDTO activar(Long id) {
        ModeloModel existente = modeloRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Modelo no encontrado con ID: " + id));

        existente.setActivo(true);
        return mapToResponseDTO(modeloRepository.save(existente));
    }

    public ModeloResponseDTO desactivar(Long id) {
        ModeloModel existente = modeloRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Modelo no encontrado con ID: " + id));

        existente.setActivo(false);
        return mapToResponseDTO(modeloRepository.save(existente));
    }

    @Transactional
    public ModeloResponseDTO actualizarImagen(Long id, MultipartFile archivo) {
        ModeloModel existente = modeloRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Modelo no encontrado con ID: " + id));

        try {
            String urlPublica = almacenamientoImagenesService.guardarImagenModelo(id, archivo);
            existente.setUrlImagen(urlPublica);
            return mapToResponseDTO(modeloRepository.save(existente));
        } catch (IllegalArgumentException e) {
            throw new BadRequestException(e.getMessage());
        } catch (IOException e) {
            throw new BadRequestException("No se pudo guardar la imagen. Verifica que el archivo sea valido.");
        }
    }

    @Transactional
    public ModeloResponseDTO eliminarImagen(Long id) {
        ModeloModel existente = modeloRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Modelo no encontrado con ID: " + id));

        existente.setUrlImagen(null);
        return mapToResponseDTO(modeloRepository.save(existente));
    }

    @Transactional
    public SincronizacionInsumosVariantesResponseDTO sincronizarInsumosVariantes(
            Long modeloId,
            Long nivelId,
            Long materialId,
            List<ModeloInsumoDTO> insumosDto) {
        ModeloModel modelo = modeloRepository.findById(modeloId)
                .orElseThrow(() -> new NotFoundException("Modelo no encontrado con ID: " + modeloId));
        NivelModel nivel = nivelRepository.findById(nivelId)
                .orElseThrow(() -> new NotFoundException("Nivel/tamaño del modelo no encontrado con ID: " + nivelId));

        if (nivel.getModelo() == null || !Objects.equals(nivel.getModelo().getId(), modelo.getId())) {
            throw new BadRequestException("El nivel/tamaño seleccionado no pertenece al modelo");
        }
        validarMaterialPlantilla(modelo, nivel, materialId);

        List<NivelInsumoModel> insumosActuales = nivelInsumoRepository.findByNivelIdOrderByMaterialNombreAscInsumoNombreAsc(nivelId);
        if (insumosActuales != null && insumosActuales.stream()
                .anyMatch(item -> item.getCostoUnitarioInicial() != null
                        && (materialId == null || item.getMaterial() != null
                        && Objects.equals(item.getMaterial().getId(), materialId)))) {
            throw new BadRequestException("Los costos por material no se pueden sincronizar a variantes sin costos propios");
        }

        Map<PlantillaInsumoKey, ModeloInsumoDTO> plantilla = normalizarPlantillaInsumos(modelo, nivel, insumosDto);
        sincronizarInsumosCategoria(nivel, List.copyOf(plantilla.values()));
        SincronizacionInsumosConteo conteo = sincronizarInsumosHeredadosEnVariantes(modelo, nivel, materialId, plantilla);

        return SincronizacionInsumosVariantesResponseDTO.builder()
                .modeloId(modelo.getId())
                .nivelId(nivel.getId())
                .nivelNombre(nivel.getNombre())
                .productosActualizados(conteo.productosActualizados())
                .insumosAgregados(conteo.insumosAgregados())
                .insumosActualizados(conteo.insumosActualizados())
                .insumosEliminados(conteo.insumosEliminados())
                .build();
    }

    private Long getProductoMaterialId(ProductoModel producto) {
        return producto != null && producto.getMaterial() != null ? producto.getMaterial().getId() : null;
    }

    private SincronizacionInsumosConteo sincronizarInsumosHeredadosEnVariantes(
            ModeloModel modelo,
            NivelModel nivel,
            Long materialId,
            Map<PlantillaInsumoKey, ModeloInsumoDTO> plantilla) {
        if (modelo == null || modelo.getId() == null || nivel == null || nivel.getId() == null) {
            return new SincronizacionInsumosConteo(0, 0, 0, 0);
        }

        int productosActualizados = 0;
        int insumosAgregados = 0;
        int insumosActualizados = 0;
        int insumosEliminados = 0;

        List<ProductoModel> productosModelo = productoRepository.findByModeloIdAndNivelId(modelo.getId(), nivel.getId());
        if (productosModelo == null || productosModelo.isEmpty()) {
            return new SincronizacionInsumosConteo(0, 0, 0, 0);
        }

        List<ProductoModel> productos = productosModelo.stream()
                .filter(producto -> materialId == null || Objects.equals(getProductoMaterialId(producto), materialId))
                .toList();

        for (ProductoModel producto : productos) {
            List<ProductoInsumoModel> actuales = productoInsumoRepository.findByProductoId(producto.getId());
            if (actuales == null) {
                actuales = List.of();
            }
            Map<Long, ProductoInsumoModel> porInsumo = actuales.stream()
                    .filter(item -> item.getInsumo() != null && item.getInsumo().getId() != null)
                    .collect(Collectors.toMap(
                            item -> item.getInsumo().getId(),
                            item -> item,
                            (primero, segundo) -> primero,
                            LinkedHashMap::new));

            List<ProductoInsumoModel> guardar = new java.util.ArrayList<>();
            List<ProductoInsumoModel> eliminar = new java.util.ArrayList<>();
            Map<Long, ModeloInsumoDTO> plantillaProducto = construirPlantillaParaProducto(plantilla, producto);

            for (ProductoInsumoModel actual : actuales) {
                Long insumoId = actual.getInsumo() != null ? actual.getInsumo().getId() : null;
                if (insumoId == null || !plantillaProducto.containsKey(insumoId)) {
                    eliminar.add(actual);
                }
            }

            for (ModeloInsumoDTO itemPlantilla : plantillaProducto.values()) {
                Long insumoId = itemPlantilla.getId();
                ProductoInsumoModel actual = porInsumo.get(insumoId);
                if (actual == null) {
                    InsumoModel insumo = insumoRepository.findById(insumoId)
                            .orElseThrow(() -> new NotFoundException("Insumo no encontrado con ID: " + insumoId));
                    guardar.add(ProductoInsumoModel.builder()
                            .producto(producto)
                            .insumo(insumo)
                            .cantidad(itemPlantilla.getCantidad())
                            .desperdicioPorcentaje(itemPlantilla.getDesperdicioPorcentaje())
                            .observaciones(OBSERVACION_HEREDADO_CATEGORIA)
                            .build());
                    continue;
                }

                boolean cambioCantidad = !Objects.equals(actual.getCantidad(), itemPlantilla.getCantidad());
                boolean cambioDesperdicio = !Objects.equals(
                        valorSeguro(actual.getDesperdicioPorcentaje()),
                        valorSeguro(itemPlantilla.getDesperdicioPorcentaje()));
                boolean cambioObservaciones = !Objects.equals(actual.getObservaciones(), OBSERVACION_HEREDADO_CATEGORIA);
                if (cambioCantidad || cambioDesperdicio || cambioObservaciones) {
                    actual.setCantidad(itemPlantilla.getCantidad());
                    actual.setDesperdicioPorcentaje(itemPlantilla.getDesperdicioPorcentaje());
                    actual.setObservaciones(OBSERVACION_HEREDADO_CATEGORIA);
                    guardar.add(actual);
                }
            }

            if (!guardar.isEmpty() || !eliminar.isEmpty()) {
                int agregadosProducto = (int) guardar.stream().filter(item -> item.getId() == null).count();
                productosActualizados++;
                insumosAgregados += agregadosProducto;
                insumosActualizados += guardar.size() - agregadosProducto;
                insumosEliminados += eliminar.size();
            }

            if (!eliminar.isEmpty()) {
                productoInsumoRepository.deleteAll(eliminar);
            }
            if (!guardar.isEmpty()) {
                productoInsumoRepository.saveAll(guardar);
            }
        }

        return new SincronizacionInsumosConteo(
                productosActualizados,
                insumosAgregados,
                insumosActualizados,
                insumosEliminados);
    }

    @Transactional
    public SincronizacionOperacionesVariantesResponseDTO sincronizarOperacionesVariantes(
            Long modeloId,
            Long nivelId,
            List<ModeloOperacionDTO> operacionesDto) {
        ModeloModel modelo = modeloRepository.findById(modeloId)
                .orElseThrow(() -> new NotFoundException("Modelo no encontrado con ID: " + modeloId));
        NivelModel nivel = nivelRepository.findById(nivelId)
                .orElseThrow(() -> new NotFoundException("Nivel/tamaño del modelo no encontrado con ID: " + nivelId));

        if (nivel.getModelo() == null || !Objects.equals(nivel.getModelo().getId(), modelo.getId())) {
            throw new BadRequestException("El nivel/tamaño seleccionado no pertenece al modelo");
        }

        List<NivelOperacionModel> operacionesActuales = nivelOperacionRepository.findByNivelIdOrderByOrdenAsc(nivelId);
        if (operacionesActuales != null && operacionesActuales.stream()
                .anyMatch(item -> item.getTiempoMinutosInicial() != null || item.getCostoMinutoInicial() != null)) {
            throw new BadRequestException("Las tarifas por material no se pueden sincronizar a variantes sin costos propios");
        }

        List<ModeloOperacionDTO> plantilla = normalizarPlantillaOperaciones(nivel, operacionesDto);
        sincronizarOperacionesCategoria(nivel, plantilla);
        SincronizacionOperacionesConteo conteo = sincronizarOperacionesHeredadasEnVariantes(modelo, nivel, plantilla);

        return SincronizacionOperacionesVariantesResponseDTO.builder()
                .modeloId(modelo.getId())
                .nivelId(nivel.getId())
                .nivelNombre(nivel.getNombre())
                .productosActualizados(conteo.productosActualizados())
                .operacionesAgregadas(conteo.operacionesAgregadas())
                .operacionesActualizadas(conteo.operacionesActualizadas())
                .operacionesEliminadas(conteo.operacionesEliminadas())
                .build();
    }

    private SincronizacionOperacionesConteo sincronizarOperacionesHeredadasEnVariantes(
            ModeloModel modelo,
            NivelModel nivel,
            List<ModeloOperacionDTO> plantilla) {
        if (modelo == null || modelo.getId() == null || nivel == null || nivel.getId() == null) {
            return new SincronizacionOperacionesConteo(0, 0, 0, 0);
        }

        int productosActualizados = 0;
        int operacionesAgregadas = 0;
        int operacionesActualizadas = 0;
        int operacionesEliminadas = 0;

        List<ProductoModel> productos = productoRepository.findByModeloIdAndNivelId(modelo.getId(), nivel.getId());
        if (productos == null || productos.isEmpty()) {
            return new SincronizacionOperacionesConteo(0, 0, 0, 0);
        }

        Map<Long, ModeloOperacionDTO> plantillaPorOperacion = plantilla.stream()
                .filter(item -> item != null && item.getId() != null)
                .collect(Collectors.toMap(
                        ModeloOperacionDTO::getId,
                        item -> item,
                        (primero, segundo) -> primero,
                        LinkedHashMap::new));

        for (ProductoModel producto : productos) {
            List<ProductoOperacionModel> actuales = productoOperacionRepository.findByProductoIdOrderByOrdenAsc(producto.getId());
            if (actuales == null) {
                actuales = List.of();
            }

            Map<Long, ProductoOperacionModel> porOperacion = actuales.stream()
                    .filter(item -> item.getOperacion() != null && item.getOperacion().getId() != null)
                    .collect(Collectors.toMap(
                            item -> item.getOperacion().getId(),
                            item -> item,
                            (primero, segundo) -> primero,
                            LinkedHashMap::new));

            List<ProductoOperacionModel> guardar = new java.util.ArrayList<>();
            List<ProductoOperacionModel> eliminar = new java.util.ArrayList<>();

            for (ProductoOperacionModel actual : actuales) {
                Long operacionId = actual.getOperacion() != null ? actual.getOperacion().getId() : null;
                if (operacionId == null || !plantillaPorOperacion.containsKey(operacionId)) {
                    eliminar.add(actual);
                }
            }

            int orden = 1;
            for (ModeloOperacionDTO itemPlantilla : plantillaPorOperacion.values()) {
                Long operacionId = itemPlantilla.getId();
                ProductoOperacionModel actual = porOperacion.get(operacionId);
                Integer cantidad = itemPlantilla.getCantidad() != null ? itemPlantilla.getCantidad() : 1;
                Integer ordenPlantilla = itemPlantilla.getOrden() != null ? itemPlantilla.getOrden() : orden;
                orden++;

                if (actual == null) {
                    OperacionModel operacion = operacionRepository.findById(operacionId)
                            .orElseThrow(() -> new NotFoundException("Operacion no encontrada con ID: " + operacionId));
                    ProductoOperacionModel nuevo = ProductoOperacionModel.builder()
                            .producto(producto)
                            .operacion(operacion)
                            .cantidad(cantidad)
                            .orden(ordenPlantilla)
                            .observaciones(OBSERVACION_HEREDADO_CATEGORIA)
                            .activo(true)
                            .build();
                    nuevo.calcularTotales();
                    guardar.add(nuevo);
                    continue;
                }

                boolean cambioCantidad = !Objects.equals(actual.getCantidad(), cantidad);
                boolean cambioOrden = !Objects.equals(actual.getOrden(), ordenPlantilla);
                boolean cambioObservaciones = !Objects.equals(actual.getObservaciones(), OBSERVACION_HEREDADO_CATEGORIA);
                boolean cambioActivo = !Boolean.TRUE.equals(actual.getActivo());
                if (cambioCantidad || cambioOrden || cambioObservaciones || cambioActivo) {
                    actual.setCantidad(cantidad);
                    actual.setOrden(ordenPlantilla);
                    actual.setObservaciones(OBSERVACION_HEREDADO_CATEGORIA);
                    actual.setActivo(true);
                    actual.calcularTotales();
                    guardar.add(actual);
                }
            }

            if (!guardar.isEmpty() || !eliminar.isEmpty()) {
                int agregadasProducto = (int) guardar.stream().filter(item -> item.getId() == null).count();
                productosActualizados++;
                operacionesAgregadas += agregadasProducto;
                operacionesActualizadas += guardar.size() - agregadasProducto;
                operacionesEliminadas += eliminar.size();
            }

            if (!eliminar.isEmpty()) {
                productoOperacionRepository.deleteAll(eliminar);
            }
            if (!guardar.isEmpty()) {
                productoOperacionRepository.saveAll(guardar);
            }
        }

        return new SincronizacionOperacionesConteo(
                productosActualizados,
                operacionesAgregadas,
                operacionesActualizadas,
                operacionesEliminadas);
    }

    @Transactional
    public SincronizacionMedidasVariantesResponseDTO sincronizarMedidasVariantes(
            Long modeloId,
            Long nivelId,
            Long materialId,
            ModeloMedidasDTO medidas) {
        ModeloModel modelo = modeloRepository.findById(modeloId)
                .orElseThrow(() -> new NotFoundException("Modelo no encontrado con ID: " + modeloId));
        NivelModel nivel = nivelRepository.findById(nivelId)
                .orElseThrow(() -> new NotFoundException("Nivel/tamaño del modelo no encontrado con ID: " + nivelId));

        if (nivel.getModelo() == null || !Objects.equals(nivel.getModelo().getId(), modelo.getId())) {
            throw new BadRequestException("El nivel/tamaño seleccionado no pertenece al modelo");
        }
        validarMaterialPlantilla(modelo, nivel, materialId);
        validarMedidaNoNegativa(nivel, medidas != null ? medidas.getAncho() : null, "ancho");
        validarMedidaNoNegativa(nivel, medidas != null ? medidas.getAlto() : null, "alto");
        validarMedidaNoNegativa(nivel, medidas != null ? medidas.getFondo() : null, "fondo");
        validarMedidaNoNegativa(nivel, medidas != null ? medidas.getPesoKg() : null, "peso fisico");
        validarMedidaNoNegativa(nivel, medidas != null ? medidas.getPesoVolumetrico() : null, "peso volumetrico");

        List<ProductoModel> productos = productoRepository.findByModeloIdAndNivelId(modeloId, nivelId).stream()
                .filter(producto -> materialId == null || Objects.equals(getProductoMaterialId(producto), materialId))
                .toList();

        for (ProductoModel producto : productos) {
            producto.setAncho(medidas != null ? medidas.getAncho() : null);
            producto.setAlto(medidas != null ? medidas.getAlto() : null);
            producto.setFondo(medidas != null ? medidas.getFondo() : null);
            producto.setPesoKg(medidas != null ? medidas.getPesoKg() : null);
            producto.setPesoVolumetrico(medidas != null ? medidas.getPesoVolumetrico() : null);
            producto.setDimensiones(normalizarDimensiones(medidas));
        }

        if (!productos.isEmpty()) {
            productoRepository.saveAll(productos);
        }

        return SincronizacionMedidasVariantesResponseDTO.builder()
                .modeloId(modelo.getId())
                .nivelId(nivel.getId())
                .nivelNombre(nivel.getNombre())
                .materialId(materialId)
                .productosActualizados(productos.size())
                .build();
    }

    private void validarMedidaNoNegativa(NivelModel nivel, Double valor, String campo) {
        if (valor != null && valor < 0) {
            throw new BadRequestException("El " + campo + " debe ser mayor o igual a cero en el nivel/tamaño " + nivel.getNombre());
        }
    }

    private String normalizarDimensiones(ModeloMedidasDTO medidas) {
        if (medidas == null) {
            return null;
        }
        if (medidas.getDimensiones() != null && !medidas.getDimensiones().isBlank()) {
            return medidas.getDimensiones().trim();
        }
        if (medidas.getAncho() != null && medidas.getAlto() != null && medidas.getFondo() != null) {
            return String.format(Locale.ROOT, "%.2f x %.2f x %.2f", medidas.getAncho(), medidas.getAlto(), medidas.getFondo());
        }
        return null;
    }

    @Transactional
    public void eliminar(Long id) {
        if (!modeloRepository.existsById(id)) {
            throw new NotFoundException("Modelo no encontrado con ID: " + id);
        }

        if (productoRepository.existsByModeloId(id)) {
            throw new BadRequestException("No se puede eliminar el modelo porque tiene productos asociados");
        }

        nivelRepository.findByModeloIdOrderByCodigoAsc(id).forEach(nivel -> {
            nivelInsumoRepository.deleteByNivelId(nivel.getId());
            nivelOperacionRepository.deleteByNivelId(nivel.getId());
        });
        nivelRepository.deleteByModeloId(id);
        modeloRepository.deleteById(id);
    }

    private ModeloCategoriaDTO mapCategoria(NivelModel nivel) {
        ModeloCategoriaDTO dto = new ModeloCategoriaDTO();
        dto.setId(nivel.getId());
        if (nivel.getCategoria() != null) {
            dto.setCategoriaId(nivel.getCategoria().getId());
        }
        dto.setCodigo(nivel.getCodigo());
        dto.setNombre(nivel.getNombre());
        dto.setDescripcion(nivel.getDescripcion());
        dto.setActivo(nivel.getActivo());
        dto.setCostoInicialPendiente(nivel.getCostoInicialPendiente());
        dto.setCostoInicialGrupos(leerMarcasCostoInicial(nivel.getCostoInicialGrupos()));
        dto.setInsumos(nivelInsumoRepository.findByNivelIdOrderByMaterialNombreAscInsumoNombreAsc(nivel.getId()).stream()
                .map(this::mapNivelInsumo)
                .toList());
        dto.setOperaciones(nivelOperacionRepository.findByNivelIdOrderByOrdenAsc(nivel.getId()).stream()
                .map(this::mapNivelOperacion)
                .toList());
        return dto;
    }

    private ModeloInsumoDTO mapNivelInsumo(NivelInsumoModel nivelInsumo) {
        InsumoModel insumo = nivelInsumo.getInsumo();
        return ModeloInsumoDTO.builder()
                .id(insumo.getId())
                .codigo(insumo.getCodigo())
                .nombre(insumo.getNombre())
                .unidadMedida(insumo.getUnidadMedida() != null ? insumo.getUnidadMedida().getSimbolo() : null)
                .tipoInsumo(insumo.getTipoInsumo())
                .materialId(nivelInsumo.getMaterial() != null ? nivelInsumo.getMaterial().getId() : null)
                .materialCodigo(nivelInsumo.getMaterial() != null ? nivelInsumo.getMaterial().getCodigo() : null)
                .materialNombre(nivelInsumo.getMaterial() != null ? nivelInsumo.getMaterial().getNombre() : null)
                .cantidad(nivelInsumo.getCantidad())
                .desperdicioPorcentaje(valorSeguro(nivelInsumo.getDesperdicioPorcentaje()))
                .costoCotizacion(valorSeguro(insumo.getCostoCotizacion()))
                .costoUnitarioInicial(nivelInsumo.getCostoUnitarioInicial())
                .costoInicial(nivelInsumo.getCostoInicial())
                .conjunto(insumo.isConjunto())
                .componentes(com.mobilesco.mobilesco_back.modules.insumo.application.usecases.ConjuntoInsumoService.componentes(insumo))
                .activo(insumo.getActivo())
                .build();
    }

    private ModeloOperacionDTO mapNivelOperacion(NivelOperacionModel nivelOperacion) {
        OperacionModel operacion = nivelOperacion.getOperacion();
        return ModeloOperacionDTO.builder()
                .id(operacion.getId())
                .codigo(operacion.getCodigo())
                .nombre(operacion.getNombre())
                .centroTrabajoNombre(operacion.getCentroTrabajo() != null
                        ? operacion.getCentroTrabajo().getNombre()
                        : null)
                .materialId(nivelOperacion.getMaterial() != null ? nivelOperacion.getMaterial().getId() : null)
                .tiempoOperacion(valorSeguro(operacion.getTiempoOperacion()))
                .costoMinuto(valorSeguro(operacion.getCostoMinuto()))
                .tiempoMinutosInicial(nivelOperacion.getTiempoMinutosInicial())
                .costoMinutoInicial(nivelOperacion.getCostoMinutoInicial())
                .costoInicial(nivelOperacion.getCostoInicial())
                .cantidad(nivelOperacion.getCantidad())
                .orden(nivelOperacion.getOrden())
                .activo(operacion.getActivo())
                .build();
    }

    private MaterialResponseDTO mapMaterial(MaterialModel material) {
        MaterialResponseDTO dto = new MaterialResponseDTO();
        dto.setId(material.getId());
        dto.setCodigo(material.getCodigo());
        dto.setNombre(material.getNombre());
        dto.setDescripcion(material.getDescripcion());
        dto.setActivo(material.getActivo());
        dto.setFechaRegistro(material.getFechaRegistro());
        dto.setFechaActualizacion(material.getFechaActualizacion());
        return dto;
    }

    private boolean existeCodigoEnClasificacion(
            Long familiaId, SubfamiliaModel subfamilia, String codigo, Long modeloId) {
        if (subfamilia != null) {
            return modeloId == null
                    ? modeloRepository.existsBySubfamiliaIdAndCodigoIgnoreCase(subfamilia.getId(), codigo)
                    : modeloRepository.existsBySubfamiliaIdAndCodigoIgnoreCaseAndIdNot(
                            subfamilia.getId(), codigo, modeloId);
        }
        return modeloId == null
                ? modeloRepository.existsByFamiliaIdAndSubfamiliaIsNullAndCodigoIgnoreCase(familiaId, codigo)
                : modeloRepository.existsByFamiliaIdAndSubfamiliaIsNullAndCodigoIgnoreCaseAndIdNot(
                        familiaId, codigo, modeloId);
    }

    private boolean existeNombreEnClasificacion(
            Long familiaId, SubfamiliaModel subfamilia, String nombre, Long modeloId) {
        if (subfamilia != null) {
            return modeloId == null
                    ? modeloRepository.existsBySubfamiliaIdAndNombreIgnoreCase(subfamilia.getId(), nombre)
                    : modeloRepository.existsBySubfamiliaIdAndNombreIgnoreCaseAndIdNot(
                            subfamilia.getId(), nombre, modeloId);
        }
        return modeloId == null
                ? modeloRepository.existsByFamiliaIdAndSubfamiliaIsNullAndNombreIgnoreCase(familiaId, nombre)
                : modeloRepository.existsByFamiliaIdAndSubfamiliaIsNullAndNombreIgnoreCaseAndIdNot(
                        familiaId, nombre, modeloId);
    }

    private SubfamiliaModel resolverSubfamilia(Long subfamiliaId, FamiliaModel familia) {
        if (subfamiliaId == null) {
            return null;
        }
        SubfamiliaModel subfamilia = subfamiliaRepository.findById(subfamiliaId)
                .orElseThrow(() -> new NotFoundException("Subfamilia no encontrada con ID: " + subfamiliaId));
        if (subfamilia.getFamilia() == null || !Objects.equals(subfamilia.getFamilia().getId(), familia.getId())) {
            throw new BadRequestException("La subfamilia seleccionada no pertenece a la familia del modelo");
        }
        return subfamilia;
    }

    private void sincronizarMateriales(ModeloModel modelo, List<Long> materialIds) {
        if (materialIds == null) {
            return;
        }

        Set<MaterialModel> materiales = new LinkedHashSet<>();
        Set<Long> idsUnicos = new HashSet<>();

        for (Long materialId : materialIds) {
            if (materialId == null || !idsUnicos.add(materialId)) {
                continue;
            }

            MaterialModel material = materialRepository.findById(materialId)
                    .orElseThrow(() -> new NotFoundException("Material no encontrado con ID: " + materialId));
            materiales.add(material);
        }

        modelo.getMateriales().clear();
        modelo.getMateriales().addAll(materiales);
    }

    private void limpiarPlantillaGlobal(ModeloModel modelo) {
        modelo.getInsumos().clear();
        modelo.getOperaciones().clear();
    }

    private Map<PlantillaInsumoKey, ModeloInsumoDTO> normalizarPlantillaInsumos(
            ModeloModel modelo,
            NivelModel nivel,
            List<ModeloInsumoDTO> insumosDto) {
        Map<PlantillaInsumoKey, ModeloInsumoDTO> plantilla = new LinkedHashMap<>();
        if (insumosDto == null) {
            return plantilla;
        }

        for (ModeloInsumoDTO item : insumosDto) {
            if (item == null || item.getId() == null) {
                continue;
            }
            validarMaterialPlantilla(modelo, nivel, item.getMaterialId());
            PlantillaInsumoKey key = new PlantillaInsumoKey(item.getMaterialId(), item.getId());
            if (plantilla.containsKey(key)) {
                throw new BadRequestException("No se pueden repetir insumos en la misma seccion del nivel/tamaño " + nivel.getNombre());
            }
            if (item.getCantidad() == null || item.getCantidad() <= 0) {
                throw new BadRequestException("La cantidad del insumo debe ser mayor a cero en el nivel/tamaño " + nivel.getNombre());
            }
            // El costo de cotizacion del insumo se calcula con sus compras; la plantilla ya no guarda costos propios.
            item.setCostoUnitarioInicial(null);
            item.setDesperdicioPorcentaje(validarDesperdicioInsumo(nivel, item.getDesperdicioPorcentaje()));
            plantilla.put(key, item);
        }
        return plantilla;
    }

    private void validarMaterialPlantilla(ModeloModel modelo, NivelModel nivel, Long materialId) {
        if (materialId == null) {
            return;
        }
        boolean asociado = modelo.getMateriales().stream()
                .anyMatch(material -> Objects.equals(material.getId(), materialId));
        if (!asociado) {
            throw new BadRequestException("El material seleccionado en el nivel/tamaño " + nivel.getNombre() + " no pertenece al modelo");
        }
    }

    private Map<Long, ModeloInsumoDTO> construirPlantillaParaProducto(
            Map<PlantillaInsumoKey, ModeloInsumoDTO> plantilla,
            ProductoModel producto) {
        Map<Long, ModeloInsumoDTO> efectiva = new LinkedHashMap<>();
        Long materialProductoId = producto.getMaterial() != null ? producto.getMaterial().getId() : null;

        plantilla.forEach((key, item) -> {
            if (Objects.equals(key.materialId(), materialProductoId)) {
                efectiva.put(key.insumoId(), item);
            }
        });

        return efectiva;
    }

    /**
     * Niveles/tamaños propios del modelo (ya no salen de un catálogo global). El orden de la lista
     * define el número: el primero es 01, el segundo 02... Si un nivel cambia de número, se regeneran
     * los SKU de sus productos; los documentos emitidos conservan su SKU guardado.
     */
    private void sincronizarCategorias(ModeloModel modelo, List<ModeloCategoriaDTO> categorias) {
        if (categorias == null || categorias.isEmpty()) {
            throw new BadRequestException("El modelo debe tener al menos un nivel o tamaño");
        }
        if (categorias.size() > 99) {
            throw new BadRequestException("Un modelo admite hasta 99 niveles o tamaños");
        }

        List<NivelModel> existentes = nivelRepository.findByModeloIdOrderByCodigoAsc(modelo.getId());
        Map<Long, String> codigoAnterior = new HashMap<>();
        existentes.forEach(item -> codigoAnterior.put(item.getId(), item.getCodigo()));
        Set<String> nombres = new HashSet<>();
        Set<Long> idsConservados = new HashSet<>();
        List<NivelModel> ordenados = new ArrayList<>();

        for (ModeloCategoriaDTO categoria : categorias) {
            String nombre = categoria.getNombre() == null ? "" : categoria.getNombre().trim();
            NivelModel nivel = categoria.getId() == null ? null : existentes.stream()
                    .filter(item -> item.getId().equals(categoria.getId())).findFirst().orElse(null);
            if (nombre.isBlank() && nivel != null) nombre = nivel.getNombre();
            if (nombre == null || nombre.isBlank()) {
                throw new BadRequestException("Escribe el nombre de cada nivel o tamaño");
            }
            if (!nombres.add(nombre.toLowerCase(Locale.ROOT))) {
                throw new BadRequestException("No se pueden repetir niveles o tamaños en el mismo modelo: " + nombre);
            }
            if (nivel == null) {
                nivel = new NivelModel();
                nivel.setModelo(modelo);
            } else {
                idsConservados.add(nivel.getId());
            }
            nivel.setNombre(nombre);
            if (categoria.getDescripcion() != null) nivel.setDescripcion(categoria.getDescripcion());
            if (categoria.getActivo() != null) nivel.setActivo(categoria.getActivo());
            else if (nivel.getActivo() == null) nivel.setActivo(true);
            if (categoria.getCostoInicialPendiente() != null) {
                nivel.setCostoInicialPendiente(categoria.getCostoInicialPendiente());
            }
            nivel.setCostoInicialGrupos(escribirMarcasCostoInicial(categoria.getCostoInicialGrupos()));
            ordenados.add(nivel);
        }

        for (NivelModel existente : existentes) {
            if (idsConservados.contains(existente.getId())) continue;
            if (productoRepository.existsByNivelId(existente.getId())) {
                throw new BadRequestException(
                        "No se puede eliminar el nivel o tamaño " + existente.getNombre() + " porque tiene productos asociados");
            }
            nivelInsumoRepository.deleteByNivelId(existente.getId());
            nivelOperacionRepository.deleteByNivelId(existente.getId());
            nivelRepository.delete(existente);
        }
        nivelRepository.flush();

        // Dos pasos para no chocar con el índice único (modelo, código) al intercambiar números.
        List<String> codigos = new ArrayList<>();
        for (int i = 0; i < ordenados.size(); i++) codigos.add(String.format(Locale.ROOT, "%02d", i + 1));
        boolean hayTemporales = false;
        for (int i = 0; i < ordenados.size(); i++) {
            NivelModel nivel = ordenados.get(i);
            if (nivel.getId() != null && !codigos.get(i).equals(nivel.getCodigo())) {
                nivel.setCodigo("T" + (i + 1));
                nivelRepository.save(nivel);
                hayTemporales = true;
            }
        }
        if (hayTemporales) nivelRepository.flush();

        List<NivelModel> renumerados = new ArrayList<>();
        for (int i = 0; i < ordenados.size(); i++) {
            NivelModel nivel = ordenados.get(i);
            nivel.setCodigo(codigos.get(i));
            NivelModel guardado = nivelRepository.save(nivel);
            ordenados.set(i, guardado);
            String anterior = codigoAnterior.get(guardado.getId());
            if (anterior != null && !anterior.equals(guardado.getCodigo())) renumerados.add(guardado);
        }
        nivelRepository.flush();
        regenerarSkuNiveles(modelo, renumerados);

        for (int i = 0; i < ordenados.size(); i++) {
            NivelModel guardado = ordenados.get(i);
            ModeloCategoriaDTO categoria = categorias.get(i);
            Map<PlantillaInsumoKey, ModeloInsumoDTO> plantilla = normalizarPlantillaInsumos(modelo, guardado, categoria.getInsumos());
            sincronizarInsumosCategoria(guardado, List.copyOf(plantilla.values()));
            sincronizarOperacionesCategoria(guardado, categoria.getOperaciones());
            if (plantilla.values().stream().noneMatch(item -> item.getCostoUnitarioInicial() != null)) {
                sincronizarInsumosHeredadosEnVariantes(modelo, guardado, null, plantilla);
            }
            sincronizarMarcasCostoInicialVariantes(modelo, guardado, plantilla, categoria.getOperaciones());
        }
    }

    private void regenerarSkuNiveles(ModeloModel modelo, List<NivelModel> niveles) {
        if (niveles.isEmpty()) return;
        List<ProductoModel> productos = new ArrayList<>();
        for (NivelModel nivel : niveles) productos.addAll(productoRepository.findByModeloIdAndNivelId(modelo.getId(), nivel.getId()));
        if (productos.isEmpty()) return;

        Map<Long, String> nuevos = new HashMap<>();
        Set<Long> ids = productos.stream().map(ProductoModel::getId).collect(Collectors.toSet());
        for (ProductoModel producto : productos) {
            String sku = ProductoService.formatoSku(modelo, producto.getNivel(), producto.getMaterial(), producto.getColor());
            productoRepository.findBySkuIgnoreCase(sku)
                    .filter(otro -> !ids.contains(otro.getId()))
                    .ifPresent(otro -> { throw new BadRequestException("El SKU " + sku + " ya lo usa otro producto; no se puede reordenar"); });
            nuevos.put(producto.getId(), sku);
        }
        for (ProductoModel producto : productos) producto.setSku("TMP-" + producto.getId());
        productoRepository.saveAllAndFlush(productos);
        for (ProductoModel producto : productos) producto.setSku(nuevos.get(producto.getId()));
        productoRepository.saveAllAndFlush(productos);
    }

    private Map<String, Map<String, Boolean>> leerMarcasCostoInicial(String valor) {
        if (valor == null || valor.isBlank()) return Map.of();
        try { return COSTO_JSON.readValue(valor, new TypeReference<>() {}); }
        catch (JacksonException e) { throw new IllegalStateException("Marcas de costo inicial inválidas", e); }
    }

    private String escribirMarcasCostoInicial(Map<String, Map<String, Boolean>> marcas) {
        if (marcas == null || marcas.isEmpty()) return null;
        try { return COSTO_JSON.writeValueAsString(marcas); }
        catch (JacksonException e) { throw new BadRequestException("Marcas de costo inicial inválidas"); }
    }

    private void sincronizarMarcasCostoInicialVariantes(ModeloModel modelo, NivelModel nivel,
            Map<PlantillaInsumoKey, ModeloInsumoDTO> insumos,
            List<ModeloOperacionDTO> operaciones) {
        for (ProductoModel producto : productoRepository.findByModeloIdAndNivelId(modelo.getId(), nivel.getId())) {
            Long materialId = getProductoMaterialId(producto);
            Map<Long, ModeloInsumoDTO> insumosProducto = construirPlantillaParaProducto(insumos, producto);
            List<ProductoInsumoModel> insumosCambiados = new java.util.ArrayList<>();
            for (ProductoInsumoModel actual : productoInsumoRepository.findByProductoId(producto.getId())) {
                Long id = actual.getInsumo() == null ? null : actual.getInsumo().getId();
                ModeloInsumoDTO plantilla = insumosProducto.get(id);
                if (plantilla != null && !Objects.equals(actual.getCostoInicial(), plantilla.getCostoInicial())) {
                    actual.setCostoInicial(Boolean.TRUE.equals(plantilla.getCostoInicial()));
                    insumosCambiados.add(actual);
                }
            }
            if (!insumosCambiados.isEmpty()) productoInsumoRepository.saveAll(insumosCambiados);

            Map<Long, ModeloOperacionDTO> operacionesProducto = (operaciones == null ? List.<ModeloOperacionDTO>of() : operaciones)
                    .stream().filter(item -> item != null && item.getId() != null && Objects.equals(item.getMaterialId(), materialId))
                    .collect(Collectors.toMap(ModeloOperacionDTO::getId, item -> item, (primero, segundo) -> primero));
            List<ProductoOperacionModel> operacionesCambiadas = new java.util.ArrayList<>();
            for (ProductoOperacionModel actual : productoOperacionRepository.findByProductoIdOrderByOrdenAsc(producto.getId())) {
                Long id = actual.getOperacion() == null ? null : actual.getOperacion().getId();
                ModeloOperacionDTO plantilla = operacionesProducto.get(id);
                if (plantilla != null && !Objects.equals(actual.getCostoInicial(), plantilla.getCostoInicial())) {
                    actual.setCostoInicial(Boolean.TRUE.equals(plantilla.getCostoInicial()));
                    operacionesCambiadas.add(actual);
                }
            }
            if (!operacionesCambiadas.isEmpty()) productoOperacionRepository.saveAll(operacionesCambiadas);
        }
    }

    private void sincronizarInsumosCategoria(NivelModel nivel, List<ModeloInsumoDTO> insumosDto) {
        nivelInsumoRepository.deleteByNivelId(nivel.getId());
        if (insumosDto == null || insumosDto.isEmpty()) {
            return;
        }

        Set<PlantillaInsumoKey> idsUnicos = new HashSet<>();
        List<NivelInsumoModel> insumos = new java.util.ArrayList<>();
        for (ModeloInsumoDTO item : insumosDto) {
            if (item == null || item.getId() == null) {
                continue;
            }
            validarMaterialPlantilla(nivel.getModelo(), nivel, item.getMaterialId());
            PlantillaInsumoKey key = new PlantillaInsumoKey(item.getMaterialId(), item.getId());
            if (!idsUnicos.add(key)) {
                throw new BadRequestException("No se pueden repetir insumos en la misma seccion del nivel/tamaño " + nivel.getNombre());
            }
            if (item.getCantidad() == null || item.getCantidad() <= 0) {
                throw new BadRequestException("La cantidad del insumo debe ser mayor a cero en el nivel/tamaño " + nivel.getNombre());
            }
            double desperdicio = validarDesperdicioInsumo(nivel, item.getDesperdicioPorcentaje());
            InsumoModel insumo = insumoRepository.findById(item.getId())
                    .orElseThrow(() -> new NotFoundException("Insumo no encontrado con ID: " + item.getId()));
            insumos.add(NivelInsumoModel.builder()
                    .nivel(nivel)
                    .insumo(insumo)
                    .costoUnitarioInicial(item.getCostoUnitarioInicial())
                    .costoInicial(Boolean.TRUE.equals(item.getCostoInicial()))
                    .material(item.getMaterialId() != null
                            ? materialRepository.findById(item.getMaterialId())
                                    .orElseThrow(() -> new NotFoundException("Material no encontrado con ID: " + item.getMaterialId()))
                            : null)
                    .cantidad(item.getCantidad())
                    .desperdicioPorcentaje(desperdicio)
                    .build());
        }
        nivelInsumoRepository.saveAll(insumos);
    }

    private List<ModeloOperacionDTO> normalizarPlantillaOperaciones(
            NivelModel nivel,
            List<ModeloOperacionDTO> operacionesDto) {
        List<ModeloOperacionDTO> plantilla = new java.util.ArrayList<>();
        if (operacionesDto == null) {
            return plantilla;
        }

        Set<String> idsUnicos = new HashSet<>();
        int orden = 1;
        for (ModeloOperacionDTO item : operacionesDto) {
            if (item == null || item.getId() == null) {
                continue;
            }
            if (!idsUnicos.add(item.getMaterialId() + ":" + item.getId())) {
                throw new BadRequestException("No se pueden repetir operaciones en el nivel/tamaño " + nivel.getNombre());
            }
            Integer cantidad = item.getCantidad() != null ? item.getCantidad() : 1;
            if (cantidad < 1) {
                throw new BadRequestException("La cantidad de la operacion debe ser al menos 1 en el nivel/tamaño " + nivel.getNombre());
            }
            if (item.getTiempoMinutosInicial() != null
                    && (!Double.isFinite(item.getTiempoMinutosInicial()) || item.getTiempoMinutosInicial() < 0)) {
                throw new BadRequestException("Los minutos de plantilla deben ser mayores o iguales a cero en el nivel/tamaño " + nivel.getNombre());
            }
            if (item.getCostoMinutoInicial() != null
                    && (!Double.isFinite(item.getCostoMinutoInicial()) || item.getCostoMinutoInicial() < 0)) {
                throw new BadRequestException("El costo por minuto de plantilla debe ser mayor o igual a cero en el nivel/tamaño " + nivel.getNombre());
            }
            plantilla.add(ModeloOperacionDTO.builder()
                    .id(item.getId())
                    .materialId(item.getMaterialId())
                    .tiempoMinutosInicial(item.getTiempoMinutosInicial())
                    .costoMinutoInicial(item.getCostoMinutoInicial())
                    .costoInicial(item.getCostoInicial())
                    .cantidad(cantidad)
                    .orden(item.getOrden() != null ? item.getOrden() : orden)
                    .build());
            orden++;
        }
        return plantilla;
    }

    private double validarDesperdicioInsumo(NivelModel nivel, Double desperdicioPorcentaje) {
        double desperdicio = desperdicioPorcentaje != null ? desperdicioPorcentaje : 0.0;
        if (desperdicio < 0) {
            throw new BadRequestException("El desperdicio del insumo debe ser mayor o igual a cero en el nivel/tamaño " + nivel.getNombre());
        }
        return desperdicio;
    }

    private double valorSeguro(Double valor) {
        return valor != null ? valor : 0.0;
    }

    private void sincronizarOperacionesCategoria(NivelModel nivel, List<ModeloOperacionDTO> operacionesDto) {
        nivelOperacionRepository.deleteByNivelId(nivel.getId());
        if (operacionesDto == null || operacionesDto.isEmpty()) {
            return;
        }

        Set<String> idsUnicos = new HashSet<>();
        List<NivelOperacionModel> operaciones = new java.util.ArrayList<>();
        int orden = 1;
        for (ModeloOperacionDTO item : operacionesDto) {
            if (item == null || item.getId() == null) {
                continue;
            }
            if (!idsUnicos.add(item.getMaterialId() + ":" + item.getId())) {
                throw new BadRequestException("No se pueden repetir operaciones en el nivel/tamaño " + nivel.getNombre());
            }
            Integer cantidad = item.getCantidad() != null ? item.getCantidad() : 1;
            if (cantidad < 1) {
                throw new BadRequestException("La cantidad de la operacion debe ser al menos 1 en el nivel/tamaño " + nivel.getNombre());
            }
            OperacionModel operacion = operacionRepository.findById(item.getId())
                    .orElseThrow(() -> new NotFoundException("Operacion no encontrada con ID: " + item.getId()));
            operaciones.add(NivelOperacionModel.builder()
                    .nivel(nivel)
                    .operacion(operacion)
                    .material(item.getMaterialId() != null ? materialRepository.findById(item.getMaterialId())
                            .orElseThrow(() -> new NotFoundException("Material no encontrado con ID: " + item.getMaterialId())) : null)
                    .tiempoMinutosInicial(item.getTiempoMinutosInicial())
                    .costoMinutoInicial(item.getCostoMinutoInicial())
                    .costoInicial(Boolean.TRUE.equals(item.getCostoInicial()))
                    .cantidad(cantidad)
                    .orden(orden++)
                    .build());
        }
        nivelOperacionRepository.saveAll(operaciones);
    }
}
