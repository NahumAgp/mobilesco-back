/*
 * PATH (direccion): mobilesco-back/src/main/java/com/mobilesco/mobilesco_back/modules/color/application/usecases/ColorServiceImpl.java
 * AUTOR: Nahum Aguilar
 * NOMBRE DE LA CLASE: ColorServiceImpl
 * CONTEXTO: Implementacion de casos de uso del modulo; orquesta reglas de negocio y puertos de salida.
 * NOTAS: Mantener desacoplamiento por interfaces; evitar dependencias directas a implementaciones concretas.
 */
package com.mobilesco.mobilesco_back.modules.color.application.usecases;

import java.io.IOException;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import com.mobilesco.mobilesco_back.dto.common.PageResponseDTO;
import com.mobilesco.mobilesco_back.modules.color.infrastructure.in.api.dtos.ColorCreateDTO;
import com.mobilesco.mobilesco_back.modules.color.infrastructure.in.api.dtos.ColorResponseDTO;
import com.mobilesco.mobilesco_back.modules.color.infrastructure.in.api.dtos.ColorUpdateDTO;
import com.mobilesco.mobilesco_back.modules.shared.application.exceptions.BadRequestException;
import com.mobilesco.mobilesco_back.modules.shared.application.exceptions.NotFoundException;
import com.mobilesco.mobilesco_back.modules.color.domain.models.ColorModel;
import com.mobilesco.mobilesco_back.modules.color.domain.models.ColorMaterialModel;
import com.mobilesco.mobilesco_back.modules.material.domain.models.MaterialModel;
import com.mobilesco.mobilesco_back.modules.material.infrastructure.out.persistence.repositories.MaterialRepository;
import com.mobilesco.mobilesco_back.modules.color.application.ports.ColorPersistencePort;
import com.mobilesco.mobilesco_back.modules.color.application.ports.ProductoColorValidationPort;
import com.mobilesco.mobilesco_back.modules.imagen.application.usecases.AlmacenamientoImagenesService;

@Service
public class ColorServiceImpl implements ColorUseCase {

    private final ColorPersistencePort colorRepository;
    private final ProductoColorValidationPort productoRepository;
    private final AlmacenamientoImagenesService almacenamientoImagenes;
    private final MaterialRepository materialRepository;

    public ColorServiceImpl(ColorPersistencePort colorRepository,
                            ProductoColorValidationPort productoRepository,
                            AlmacenamientoImagenesService almacenamientoImagenes,
                            MaterialRepository materialRepository) {
        this.colorRepository = colorRepository;
        this.productoRepository = productoRepository;
        this.almacenamientoImagenes = almacenamientoImagenes;
        this.materialRepository = materialRepository;
    }

    // ========== MAPPER ==========

    private ColorResponseDTO mapToResponseDTO(ColorModel color) {
        ColorResponseDTO dto = new ColorResponseDTO();
        dto.setId(color.getId());
        dto.setCodigo(color.getCodigo());
        dto.setNombre(color.getNombre());
        dto.setDescripcion(color.getDescripcion());
        dto.setHex(color.getHex());
        dto.setUrlImagen(color.getUrlImagen());
        dto.setMateriales(color.getMateriales().stream()
                .map(liga -> new ColorResponseDTO.MaterialDTO(
                        liga.getMaterial().getId(),
                        liga.getMaterial().getNombre(),
                        liga.getUrlImagen()))
                .sorted(Comparator.comparing(ColorResponseDTO.MaterialDTO::materialNombre,
                        Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER)))
                .toList());
        dto.setActivo(color.getActivo());
        dto.setCreatedAt(color.getCreatedAt());
        return dto;
    }

    private List<ColorResponseDTO> mapToResponseDTOList(List<ColorModel> colores) {
        return colores.stream()
                .map(this::mapToResponseDTO)
                .collect(Collectors.toList());
    }

    // ========== CREATE ==========

    public synchronized ColorResponseDTO crear(ColorCreateDTO dto) {
        if (colorRepository.existsByNombre(dto.getNombre())) {
            throw new BadRequestException("Ya existe un color con el nombre: " + dto.getNombre());
        }

        ColorModel color = new ColorModel();
        color.setCodigo(sugerirCodigo(dto.getNombre()));
        color.setNombre(dto.getNombre());
        color.setDescripcion(dto.getDescripcion());
        color.setHex(dto.getHex());
        color.setActivo(true);

        ColorModel guardado = colorRepository.save(color);
        return mapToResponseDTO(guardado);
    }

    public String sugerirCodigo(String nombre) {
        return ColorCodeGenerator.generate(nombre, colorRepository.findAll().stream()
                .map(ColorModel::getCodigo)
                .toList());
    }

    // ========== READ ==========

    public List<ColorResponseDTO> obtenerTodos() {
        return mapToResponseDTOList(colorRepository.findAll());
    }

    public PageResponseDTO<ColorResponseDTO> obtenerPaginado(Boolean activo, String busqueda, Pageable pageable) {
        Page<ColorResponseDTO> page = colorRepository.buscarPaginado(activo, normalizarFiltro(busqueda), pageable)
                .map(this::mapToResponseDTO);

        return new PageResponseDTO<>(
                page.getContent(),
                page.getNumber(),
                page.getSize(),
                page.getTotalElements(),
                page.getTotalPages());
    }

    public List<ColorResponseDTO> obtenerActivos() {
        return mapToResponseDTOList(colorRepository.findByActivo(true));
    }

    public ColorResponseDTO obtenerPorId(Long id) {
        ColorModel color = colorRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Color no encontrado con ID: " + id));
        return mapToResponseDTO(color);
    }

    public ColorResponseDTO obtenerPorNombre(String nombre) {
        ColorModel color = colorRepository.findByNombre(nombre)
                .orElseThrow(() -> new NotFoundException("Color no encontrado con nombre: " + nombre));
        return mapToResponseDTO(color);
    }

    // ========== UPDATE ==========

    public ColorResponseDTO actualizar(Long id, ColorUpdateDTO dto) {

        ColorModel existente = colorRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Color no encontrado con ID: " + id));

        if (dto.getCodigo() != null && !dto.getCodigo().equals(existente.getCodigo())) {
            if (colorRepository.existsByCodigoAndIdNot(dto.getCodigo(), id)) {
                throw new BadRequestException("Ya existe un color con el codigo: " + dto.getCodigo());
            }
            existente.setCodigo(dto.getCodigo());
        }

        if (dto.getNombre() != null && !dto.getNombre().equals(existente.getNombre())) {
            if (colorRepository.existsByNombreAndIdNot(dto.getNombre(), id)) {
                throw new BadRequestException("Ya existe un color con el nombre: " + dto.getNombre());
            }
            existente.setNombre(dto.getNombre());
        }

        if (dto.getDescripcion() != null) {
            existente.setDescripcion(dto.getDescripcion());
        }

        if (dto.getHex() != null) {
            existente.setHex(dto.getHex());
        }

        if (dto.getActivo() != null) {
            existente.setActivo(dto.getActivo());
        }

        ColorModel actualizado = colorRepository.save(existente);
        return mapToResponseDTO(actualizado);
    }

    // ========== FOTO ==========

    public ColorResponseDTO actualizarImagen(Long id, MultipartFile archivo) {
        ColorModel existente = colorRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Color no encontrado con ID: " + id));
        String anterior = existente.getUrlImagen();
        try {
            existente.setUrlImagen(almacenamientoImagenes.guardarImagenColor(id, archivo));
        } catch (IllegalArgumentException e) {
            throw new BadRequestException(e.getMessage());
        } catch (IOException e) {
            throw new BadRequestException("No se pudo guardar la foto. Verifica que el archivo sea valido.");
        }
        ColorModel guardado = colorRepository.save(existente);
        borrarArchivo(anterior);
        return mapToResponseDTO(guardado);
    }

    public ColorResponseDTO eliminarImagen(Long id) {
        ColorModel existente = colorRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Color no encontrado con ID: " + id));
        String anterior = existente.getUrlImagen();
        existente.setUrlImagen(null);
        ColorModel guardado = colorRepository.save(existente);
        borrarArchivo(anterior);
        return mapToResponseDTO(guardado);
    }

    /** Agrega el color a un material, sin foto (sólido). Si ya pertenece a él, no cambia nada. */
    @Transactional
    public ColorResponseDTO agregarMaterial(Long id, Long materialId) {
        ColorModel existente = buscarColor(id);
        existente.ligar(buscarMaterial(materialId));
        return mapToResponseDTO(colorRepository.save(existente));
    }

    /** Foto del color en un material (lo agrega al material si aún no pertenece a él). Reemplaza la anterior. */
    @Transactional
    public ColorResponseDTO guardarImagenMaterial(Long id, Long materialId, MultipartFile archivo) {
        ColorModel existente = buscarColor(id);
        MaterialModel material = buscarMaterial(materialId);
        String nueva;
        try {
            nueva = almacenamientoImagenes.guardarImagenColor(id, archivo);
        } catch (IllegalArgumentException e) {
            throw new BadRequestException(e.getMessage());
        } catch (IOException e) {
            throw new BadRequestException("No se pudo guardar la foto. Verifica que el archivo sea valido.");
        }
        ColorMaterialModel liga = existente.ligar(material);
        String anterior = liga.getUrlImagen();
        liga.setUrlImagen(nueva);
        ColorModel guardado = colorRepository.save(existente);
        borrarArchivo(anterior);
        return mapToResponseDTO(guardado);
    }

    /** Quita la foto del color en ese material: sigue en el material, en color sólido. */
    @Transactional
    public ColorResponseDTO eliminarImagenMaterial(Long id, Long materialId) {
        ColorModel existente = buscarColor(id);
        ColorMaterialModel liga = existente.enMaterial(materialId);
        if (liga == null || liga.getUrlImagen() == null) {
            return mapToResponseDTO(existente);
        }
        String anterior = liga.getUrlImagen();
        liga.setUrlImagen(null);
        ColorModel guardado = colorRepository.save(existente);
        borrarArchivo(anterior);
        return mapToResponseDTO(guardado);
    }

    /** Quita el color de un material. No se permite si hay productos de ese material con ese color. */
    @Transactional
    public ColorResponseDTO quitarMaterial(Long id, Long materialId) {
        ColorModel existente = buscarColor(id);
        ColorMaterialModel liga = existente.enMaterial(materialId);
        if (liga == null) {
            return mapToResponseDTO(existente);
        }
        if (productoRepository.existsByColorIdAndMaterialId(id, materialId)) {
            throw new BadRequestException("No se puede quitar " + existente.getNombre() + " de "
                    + liga.getMaterial().getNombre() + " porque hay productos con esa combinación.");
        }
        existente.getMateriales().remove(liga);
        ColorModel guardado = colorRepository.save(existente);
        borrarArchivo(liga.getUrlImagen());
        return mapToResponseDTO(guardado);
    }

    private ColorModel buscarColor(Long id) {
        return colorRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Color no encontrado con ID: " + id));
    }

    private MaterialModel buscarMaterial(Long materialId) {
        return materialRepository.findById(materialId)
                .orElseThrow(() -> new NotFoundException("Material no encontrado con ID: " + materialId));
    }

    /** Un archivo que no se pudo borrar no debe impedir el cambio: solo queda huérfano en uploads. */
    private void borrarArchivo(String urlPublica) {
        if (urlPublica == null) {
            return;
        }
        try {
            almacenamientoImagenes.eliminarImagenPublica(urlPublica);
        } catch (IOException | RuntimeException ignored) {
            // sin efecto en el color
        }
    }

    public ColorResponseDTO activar(Long id) {
        ColorModel existente = colorRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Color no encontrado con ID: " + id));

        existente.setActivo(true);
        return mapToResponseDTO(colorRepository.save(existente));
    }

    public ColorResponseDTO desactivar(Long id) {
        ColorModel existente = colorRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Color no encontrado con ID: " + id));

        existente.setActivo(false);
        return mapToResponseDTO(colorRepository.save(existente));
    }

    // ========== DELETE ==========

    public void eliminar(Long id) {
        if (!colorRepository.existsById(id)) {
            throw new NotFoundException("Color no encontrado con ID: " + id);
        }

        if (productoRepository.existsByColorId(id)) {
            throw new BadRequestException("No se puede eliminar el color porque tiene productos asociados");
        }

        List<String> fotos = colorRepository.findById(id)
                .map(color -> java.util.stream.Stream.concat(
                                java.util.stream.Stream.of(color.getUrlImagen()),
                                color.getMateriales().stream().map(ColorMaterialModel::getUrlImagen))
                        .filter(Objects::nonNull)
                        .toList())
                .orElse(List.of());
        colorRepository.deleteById(id);
        fotos.forEach(this::borrarArchivo);
    }

    private String normalizarFiltro(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim().replaceAll("\\s+", " ");
    }
}





