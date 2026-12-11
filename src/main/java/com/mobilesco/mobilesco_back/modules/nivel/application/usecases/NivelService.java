package com.mobilesco.mobilesco_back.modules.nivel.application.usecases;

import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.mobilesco.mobilesco_back.dto.common.PageResponseDTO;
import com.mobilesco.mobilesco_back.modules.modelo.domain.models.ModeloModel;
import com.mobilesco.mobilesco_back.modules.modelo.infrastructure.out.persistence.repositories.ModeloRepository;
import com.mobilesco.mobilesco_back.modules.categoria.infrastructure.out.persistence.repositories.CategoriaRepository;
import com.mobilesco.mobilesco_back.modules.nivel.domain.models.NivelModel;
import com.mobilesco.mobilesco_back.modules.nivel.infrastructure.in.api.dtos.NivelCreateDTO;
import com.mobilesco.mobilesco_back.modules.nivel.infrastructure.in.api.dtos.NivelResponseDTO;
import com.mobilesco.mobilesco_back.modules.nivel.infrastructure.in.api.dtos.NivelUpdateDTO;
import com.mobilesco.mobilesco_back.modules.nivel.infrastructure.out.persistence.repositories.NivelRepository;
import com.mobilesco.mobilesco_back.modules.producto.infrastructure.out.persistence.repositories.ProductoRepository;
import com.mobilesco.mobilesco_back.modules.shared.application.exceptions.BadRequestException;
import com.mobilesco.mobilesco_back.modules.shared.application.exceptions.NotFoundException;
import com.mobilesco.mobilesco_back.modules.shared.infrastructure.excel.ExcelReportBuilder;

@Service
public class NivelService {

    private final NivelRepository nivelRepository;
    private final ProductoRepository productoRepository;
    private final ModeloRepository modeloRepository;
    private final CategoriaRepository categoriaRepository;

    public NivelService(NivelRepository nivelRepository,
                        ProductoRepository productoRepository,
                        ModeloRepository modeloRepository,
                        CategoriaRepository categoriaRepository) {
        this.nivelRepository = nivelRepository;
        this.productoRepository = productoRepository;
        this.modeloRepository = modeloRepository;
        this.categoriaRepository = categoriaRepository;
    }

    @Transactional
    public synchronized NivelResponseDTO crear(NivelCreateDTO dto) {
        ModeloModel modelo = obtenerModelo(dto.getModeloId());

        // Cada modelo tiene sus propios niveles/tamaños; el nombre solo debe ser único dentro del modelo.
        String nombre = nombreValido(dto.getNombre());
        if (nivelRepository.existsByModeloIdAndNombreIgnoreCase(modelo.getId(), nombre)) {
            throw new BadRequestException("El modelo ya tiene un nivel o tamaño llamado: " + nombre);
        }

        NivelModel nivel = new NivelModel();
        nivel.setCodigo(generarSiguienteCodigo(modelo.getId()));
        nivel.setNombre(nombre);
        nivel.setDescripcion(dto.getDescripcion());
        nivel.setActivo(true);
        nivel.setModelo(modelo);

        return mapToResponseDTO(nivelRepository.save(nivel));
    }

    public String sugerirCodigo(String nombre, Long modeloId) {
        obtenerModelo(modeloId);
        return generarSiguienteCodigo(modeloId);
    }

    @Transactional(readOnly = true)
    public List<NivelResponseDTO> obtenerTodos() {
        return mapToResponseDTOList(nivelRepository.findAll());
    }

    @Transactional(readOnly = true)
    public PageResponseDTO<NivelResponseDTO> obtenerPaginado(Boolean activo, String busqueda, Pageable pageable) {
        Page<NivelResponseDTO> page = nivelRepository.buscarPaginado(activo, normalizarFiltro(busqueda), pageable)
                .map(this::mapToResponseDTO);

        return new PageResponseDTO<>(
                page.getContent(),
                page.getNumber(),
                page.getSize(),
                page.getTotalElements(),
                page.getTotalPages());
    }

    @Transactional(readOnly = true)
    public List<NivelResponseDTO> obtenerActivos() {
        return mapToResponseDTOList(nivelRepository.findByActivo(true));
    }

    @Transactional(readOnly = true)
    public List<NivelResponseDTO> obtenerPorModelo(Long modeloId, boolean soloActivos) {
        obtenerModelo(modeloId);
        return mapToResponseDTOList(soloActivos
                ? nivelRepository.findByModeloIdAndActivoTrueOrderByCodigoAsc(modeloId)
                : nivelRepository.findByModeloIdOrderByCodigoAsc(modeloId));
    }

    @Transactional(readOnly = true)
    public NivelResponseDTO obtenerPorId(Long id) {
        return mapToResponseDTO(obtenerNivel(id));
    }

    @Transactional(readOnly = true)
    public NivelResponseDTO obtenerPorCodigo(String codigo) {
        NivelModel nivel = nivelRepository.findAll().stream()
                .filter(item -> item.getCodigo().equalsIgnoreCase(codigo))
                .findFirst()
                .orElseThrow(() -> new NotFoundException("Nivel no encontrado con codigo: " + codigo));
        return mapToResponseDTO(nivel);
    }

    @Transactional(readOnly = true)
    public NivelResponseDTO obtenerPorNombre(String nombre) {
        NivelModel nivel = nivelRepository.findAll().stream()
                .filter(item -> item.getNombre().equalsIgnoreCase(nombre))
                .findFirst()
                .orElseThrow(() -> new NotFoundException("Nivel no encontrado con nombre: " + nombre));
        return mapToResponseDTO(nivel);
    }

    @Transactional
    public NivelResponseDTO activar(Long id) {
        NivelModel nivel = obtenerNivel(id);
        nivel.setActivo(true);
        return mapToResponseDTO(nivelRepository.save(nivel));
    }

    @Transactional
    public NivelResponseDTO desactivar(Long id) {
        NivelModel nivel = obtenerNivel(id);
        if (Boolean.TRUE.equals(nivel.getActivo())
                && nivelRepository.countByModeloIdAndActivoTrue(nivel.getModelo().getId()) <= 1) {
            throw new BadRequestException("El modelo debe conservar al menos un nivel/tamaño activo");
        }
        nivel.setActivo(false);
        return mapToResponseDTO(nivelRepository.save(nivel));
    }

    @Transactional
    public NivelResponseDTO actualizar(Long id, NivelUpdateDTO dto) {
        NivelModel existente = obtenerNivel(id);
        Long modeloId = existente.getModelo().getId();

        if (dto.getCodigo() != null && !dto.getCodigo().equalsIgnoreCase(existente.getCodigo())) {
            if (nivelRepository.existsByModeloIdAndCodigoIgnoreCaseAndIdNot(modeloId, dto.getCodigo(), id)) {
                throw new BadRequestException("Ya existe un nivel/tamaño con el código: " + dto.getCodigo());
            }
            existente.setCodigo(dto.getCodigo().trim().toUpperCase(Locale.ROOT));
        }

        if (dto.getNombre() != null) {
            String nombre = nombreValido(dto.getNombre());
            if (nivelRepository.existsByModeloIdAndNombreIgnoreCaseAndIdNot(modeloId, nombre, id)) {
                throw new BadRequestException("El modelo ya tiene un nivel o tamaño llamado: " + nombre);
            }
            existente.setNombre(nombre);
        }
        if (dto.getDescripcion() != null) {
            existente.setDescripcion(dto.getDescripcion());
        }

        if (dto.getActivo() != null) {
            if (Boolean.FALSE.equals(dto.getActivo())
                    && Boolean.TRUE.equals(existente.getActivo())
                    && nivelRepository.countByModeloIdAndActivoTrue(modeloId) <= 1) {
                throw new BadRequestException("El modelo debe conservar al menos un nivel/tamaño activo");
            }
            existente.setActivo(dto.getActivo());
        }
        if (dto.getCostoInicialPendiente() != null) {
            existente.setCostoInicialPendiente(dto.getCostoInicialPendiente());
        }

        return mapToResponseDTO(nivelRepository.save(existente));
    }

    @Transactional
    public void eliminar(Long id) {
        NivelModel nivel = obtenerNivel(id);

        if (productoRepository.existsByNivelId(id)) {
            throw new BadRequestException("No se puede eliminar el nivel/tamaño porque tiene productos asociados");
        }
        if (nivelRepository.countByModeloId(nivel.getModelo().getId()) <= 1) {
            throw new BadRequestException("El modelo debe conservar al menos un nivel/tamaño");
        }

        nivelRepository.delete(nivel);
    }

    @Transactional(readOnly = true)
    public byte[] generarReporteExcel(Boolean activo, String busqueda, String sortBy, String direction) {
        List<NivelResponseDTO> filtrados = nivelRepository.findAll().stream()
                .map(this::mapToResponseDTO)
                .filter(nivel -> activo == null || Objects.equals(nivel.getActivo(), activo))
                .filter(nivel -> coincideBusqueda(nivel, busqueda))
                .collect(Collectors.toList());

        String[] headers = {
                "ID", "Codigo", "Nombre", "Modelo", "Descripcion", "Estado", "Creado"
        };

        return ExcelReportBuilder.generate(
                "Niveles-Tamaños",
                "Reporte de niveles/tamaños por modelo",
                headers,
                filtrados.stream()
                        .map(nivel -> new Object[] {
                                nivel.getId() != null ? nivel.getId() : 0L,
                                nivel.getCodigo() == null ? "" : nivel.getCodigo(),
                                nivel.getNombre() == null ? "" : nivel.getNombre(),
                                nivel.getModeloNombre() == null ? "" : nivel.getModeloNombre(),
                                nivel.getDescripcion() == null ? "" : nivel.getDescripcion(),
                                Boolean.TRUE.equals(nivel.getActivo()) ? "Activo" : "Inactivo",
                                nivel.getCreatedAt() != null ? nivel.getCreatedAt().toString() : ""
                        })
                        .collect(Collectors.toList()));
    }

    private ModeloModel obtenerModelo(Long modeloId) {
        return modeloRepository.findById(modeloId)
                .orElseThrow(() -> new NotFoundException("Modelo no encontrado con ID: " + modeloId));
    }

    private NivelModel obtenerNivel(Long id) {
        return nivelRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Nivel no encontrado con ID: " + id));
    }


    private NivelResponseDTO mapToResponseDTO(NivelModel nivel) {
        NivelResponseDTO dto = new NivelResponseDTO();
        dto.setId(nivel.getId());
        dto.setCodigo(nivel.getCodigo());
        dto.setNombre(nivel.getNombre());
        dto.setDescripcion(nivel.getDescripcion());
        dto.setActivo(nivel.getActivo());
        dto.setCostoInicialPendiente(nivel.getCostoInicialPendiente());
        dto.setCreatedAt(nivel.getCreatedAt());
        if (nivel.getModelo() != null) {
            dto.setModeloId(nivel.getModelo().getId());
            dto.setModeloNombre(nivel.getModelo().getNombre());
        }
        if (nivel.getCategoria() != null) {
            dto.setCategoriaId(nivel.getCategoria().getId());
            dto.setCategoriaNombre(nivel.getCategoria().getNombre());
        }
        return dto;
    }

    private List<NivelResponseDTO> mapToResponseDTOList(List<NivelModel> niveles) {
        return niveles.stream().map(this::mapToResponseDTO).collect(Collectors.toList());
    }

    private String nombreValido(String nombre) {
        String limpio = nombre == null ? "" : nombre.trim();
        if (limpio.isBlank()) {
            throw new BadRequestException("El nombre del nivel o tamaño es obligatorio");
        }
        return limpio;
    }

    private String generarSiguienteCodigo(Long modeloId) {
        List<NivelModel> niveles = nivelRepository.findByModeloIdOrderByCodigoAsc(modeloId);
        int siguiente = niveles.stream()
                .map(NivelModel::getCodigo)
                .mapToInt(this::parseCodigoSecuencial)
                .max()
                .orElse(0) + 1;
        return String.format(Locale.ROOT, "%02d", siguiente);
    }

    private int parseCodigoSecuencial(String codigo) {
        if (codigo == null || codigo.isBlank()) {
            return 0;
        }
        try {
            return Integer.parseInt(codigo.trim());
        } catch (NumberFormatException ex) {
            return 0;
        }
    }

    private boolean coincideBusqueda(NivelResponseDTO nivel, String busqueda) {
        if (busqueda == null || busqueda.isBlank()) {
            return true;
        }

        String termino = busqueda.trim().toLowerCase(Locale.ROOT);
        return Stream.of(
                        nivel.getId() != null ? String.valueOf(nivel.getId()) : null,
                        nivel.getCodigo(),
                        nivel.getNombre(),
                        nivel.getModeloNombre(),
                        nivel.getDescripcion())
                .filter(valor -> valor != null && !valor.isBlank())
                .map(valor -> valor.toLowerCase(Locale.ROOT))
                .anyMatch(valor -> valor.contains(termino));
    }

    private String normalizarFiltro(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim().replaceAll("\\s+", " ");
    }

}
