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
import com.mobilesco.mobilesco_back.modules.color.domain.models.ColorMaterialImagenModel;
import com.mobilesco.mobilesco_back.modules.color.domain.models.ColorModel;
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
        dto.setImagenesPorMaterial(color.getImagenesPorMaterial().stream()
                .filter(imagen -> imagen.getMaterial() != null)
                .map(imagen -> new ColorResponseDTO.ImagenMaterialDTO(
                        imagen.getMaterial().getId(),
                        imagen.getMaterial().getNombre(),
                        imagen.getUrlImagen()))
                .sorted(Comparator.comparing(ColorResponseDTO.ImagenMaterialDTO::materialNombre,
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

    /** Sube o reemplaza la foto del color en un material (BLANCO en formaica, en panelart...). */
    @Transactional
    public ColorResponseDTO actualizarImagenMaterial(Long id, Long materialId, MultipartFile archivo) {
        ColorModel existente = colorRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Color no encontrado con ID: " + id));
        MaterialModel material = materialRepository.findById(materialId)
                .orElseThrow(() -> new NotFoundException("Material no encontrado con ID: " + materialId));
        String nueva;
        try {
            nueva = almacenamientoImagenes.guardarImagenColor(id, archivo);
        } catch (IllegalArgumentException e) {
            throw new BadRequestException(e.getMessage());
        } catch (IOException e) {
            throw new BadRequestException("No se pudo guardar la foto. Verifica que el archivo sea valido.");
        }
        ColorMaterialImagenModel imagen = buscarImagenMaterial(existente, materialId);
        String anterior = null;
        if (imagen == null) {
            imagen = new ColorMaterialImagenModel();
            imagen.setColor(existente);
            imagen.setMaterial(material);
            existente.getImagenesPorMaterial().add(imagen);
        } else {
            anterior = imagen.getUrlImagen();
        }
        imagen.setUrlImagen(nueva);
        ColorModel guardado = colorRepository.save(existente);
        borrarArchivo(anterior);
        return mapToResponseDTO(guardado);
    }

    @Transactional
    public ColorResponseDTO eliminarImagenMaterial(Long id, Long materialId) {
        ColorModel existente = colorRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Color no encontrado con ID: " + id));
        ColorMaterialImagenModel imagen = buscarImagenMaterial(existente, materialId);
        if (imagen == null) {
            return mapToResponseDTO(existente);
        }
        existente.getImagenesPorMaterial().remove(imagen);
        ColorModel guardado = colorRepository.save(existente);
        borrarArchivo(imagen.getUrlImagen());
        return mapToResponseDTO(guardado);
    }

    private ColorMaterialImagenModel buscarImagenMaterial(ColorModel color, Long materialId) {
        return color.getImagenesPorMaterial().stream()
                .filter(imagen -> imagen.getMaterial() != null
                        && Objects.equals(imagen.getMaterial().getId(), materialId))
                .findFirst()
                .orElse(null);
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
                                color.getImagenesPorMaterial().stream().map(ColorMaterialImagenModel::getUrlImagen))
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





