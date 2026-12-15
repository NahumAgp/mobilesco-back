package com.mobilesco.mobilesco_back.modules.almacen.application.usecases;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import com.mobilesco.mobilesco_back.modules.almacen.domain.models.AlmacenModel;
import com.mobilesco.mobilesco_back.modules.almacen.infrastructure.in.api.dtos.AlmacenRequestDTO;
import com.mobilesco.mobilesco_back.modules.almacen.infrastructure.in.api.dtos.AlmacenResponseDTO;
import com.mobilesco.mobilesco_back.modules.almacen.infrastructure.in.api.dtos.InsumoUbicadoDTO;
import com.mobilesco.mobilesco_back.modules.almacen.infrastructure.out.persistence.repositories.AlmacenRepository;
import com.mobilesco.mobilesco_back.modules.shared.application.exceptions.BadRequestException;
import com.mobilesco.mobilesco_back.modules.shared.application.exceptions.NotFoundException;

@Service
public class AlmacenService {

    private final AlmacenRepository almacenRepository;

    public AlmacenService(AlmacenRepository almacenRepository) {
        this.almacenRepository = almacenRepository;
    }

    @Transactional(readOnly = true)
    public List<AlmacenResponseDTO> listar(boolean soloActivos) {
        List<AlmacenModel> almacenes = soloActivos
                ? almacenRepository.findByActivoTrueOrderByNombreAsc()
                : almacenRepository.findAllByOrderByActivoDescNombreAsc();
        Map<Long, long[]> resumen = resumenPorAlmacen();
        return almacenes.stream()
                .map(almacen -> mapToResponseDTO(almacen, resumen.get(almacen.getId())))
                .toList();
    }

    /** Insumos activos del almacen con su ubicacion, para dibujar el mapa. */
    @Transactional(readOnly = true)
    public List<InsumoUbicadoDTO> insumosUbicados(Long id) {
        return almacenRepository.insumosUbicados(buscar(id).getId());
    }

    @Transactional
    public AlmacenResponseDTO crear(AlmacenRequestDTO dto) {
        String nombre = limpiarNombreObligatorio(dto.getNombre());
        validarNombreUnico(nombre, null);

        AlmacenModel almacen = new AlmacenModel();
        almacen.setNombre(nombre);
        almacen.setDescripcion(limpiarTexto(dto.getDescripcion()));
        almacen.setActivo(true);
        return mapToResponseDTO(almacenRepository.save(almacen), null);
    }

    @Transactional
    public AlmacenResponseDTO actualizar(Long id, AlmacenRequestDTO dto) {
        AlmacenModel almacen = buscar(id);
        String nombre = limpiarNombreObligatorio(dto.getNombre());
        validarNombreUnico(nombre, id);
        if (AlmacenModel.NOMBRE_GENERALES.equals(almacen.getNombreNormalizado())
                && !AlmacenModel.NOMBRE_GENERALES.equals(AlmacenModel.normalizarNombre(nombre))) {
            throw new BadRequestException("El almacén Generales recibe los insumos sin almacén; no se puede renombrar");
        }
        almacen.setNombre(nombre);
        almacen.setDescripcion(limpiarTexto(dto.getDescripcion()));
        AlmacenModel guardado = almacenRepository.save(almacen);
        return mapToResponseDTO(guardado, resumenPorAlmacen().get(guardado.getId()));
    }

    @Transactional
    public AlmacenResponseDTO actualizarEstado(Long id, Boolean activo) {
        if (activo == null) {
            throw new BadRequestException("Debes indicar si el almacén estará activo");
        }
        AlmacenModel almacen = buscar(id);
        long[] resumen = resumenPorAlmacen().get(id);
        if (!activo) {
            if (AlmacenModel.NOMBRE_GENERALES.equals(almacen.getNombreNormalizado())) {
                throw new BadRequestException("El almacén Generales no se puede desactivar");
            }
            if (resumen != null && resumen[1] > 0) {
                throw new BadRequestException(String.format(
                        "El almacén tiene %d insumo(s) activo(s). Muévelos a otro almacén antes de desactivarlo",
                        resumen[1]));
            }
        }
        almacen.setActivo(activo);
        return mapToResponseDTO(almacenRepository.save(almacen), resumen);
    }

    /**
     * Almacen para un insumo: el indicado (debe estar activo) o Generales si no se indica.
     */
    @Transactional(readOnly = true)
    public AlmacenModel resolverParaInsumo(Long almacenId) {
        if (almacenId == null) {
            return almacenRepository.findByNombreNormalizado(AlmacenModel.NOMBRE_GENERALES)
                    .orElseThrow(() -> new BadRequestException("Selecciona el almacén del insumo"));
        }
        AlmacenModel almacen = buscar(almacenId);
        if (!Boolean.TRUE.equals(almacen.getActivo())) {
            throw new BadRequestException("El almacén " + almacen.getNombre() + " está inactivo");
        }
        return almacen;
    }

    private AlmacenModel buscar(Long id) {
        return almacenRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Almacén no encontrado"));
    }

    /** [total, activos, stockBajo] por almacen. */
    private Map<Long, long[]> resumenPorAlmacen() {
        Map<Long, long[]> resumen = new HashMap<>();
        for (Object[] fila : almacenRepository.resumenInsumosPorAlmacen()) {
            resumen.put(((Number) fila[0]).longValue(), new long[] {
                    numero(fila[1]), numero(fila[2]), numero(fila[3])
            });
        }
        return resumen;
    }

    private static long numero(Object valor) {
        return valor == null ? 0L : ((Number) valor).longValue();
    }

    private AlmacenResponseDTO mapToResponseDTO(AlmacenModel model, long[] resumen) {
        AlmacenResponseDTO dto = new AlmacenResponseDTO();
        dto.setId(model.getId());
        dto.setNombre(model.getNombre());
        dto.setDescripcion(model.getDescripcion());
        dto.setActivo(model.getActivo());
        dto.setFechaRegistro(model.getFechaRegistro());
        if (resumen != null) {
            dto.setTotalInsumos(resumen[0]);
            dto.setInsumosActivos(resumen[1]);
            dto.setInsumosStockBajo(resumen[2]);
        }
        return dto;
    }

    private void validarNombreUnico(String nombre, Long idActual) {
        almacenRepository.findByNombreNormalizado(AlmacenModel.normalizarNombre(nombre))
                .ifPresent(existente -> {
                    if (idActual == null || !existente.getId().equals(idActual)) {
                        throw new BadRequestException("Ya existe un almacén con ese nombre");
                    }
                });
    }

    private String limpiarNombreObligatorio(String nombre) {
        String limpio = limpiarTexto(nombre);
        if (!StringUtils.hasText(limpio)) {
            throw new BadRequestException("El nombre del almacén es obligatorio");
        }
        return limpio;
    }

    private String limpiarTexto(String value) {
        if (!StringUtils.hasText(value)) {
            return null;
        }
        return value.trim().replaceAll("\\s+", " ");
    }
}
