package com.mobilesco.mobilesco_back.modules.complemento.application.usecases;

import java.util.List;
import java.util.Locale;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.mobilesco.mobilesco_back.modules.complemento.domain.models.ComplementoModeloModel;
import com.mobilesco.mobilesco_back.modules.complemento.domain.models.ComplementoTipoModel;
import com.mobilesco.mobilesco_back.modules.complemento.infrastructure.in.api.dtos.ComplementoModeloRequestDTO;
import com.mobilesco.mobilesco_back.modules.complemento.infrastructure.in.api.dtos.ComplementoModeloResponseDTO;
import com.mobilesco.mobilesco_back.modules.complemento.infrastructure.in.api.dtos.ComplementoTipoRequestDTO;
import com.mobilesco.mobilesco_back.modules.complemento.infrastructure.in.api.dtos.ComplementoTipoResponseDTO;
import com.mobilesco.mobilesco_back.modules.complemento.infrastructure.out.persistence.repositories.ComplementoModeloRepository;
import com.mobilesco.mobilesco_back.modules.complemento.infrastructure.out.persistence.repositories.ComplementoTipoRepository;
import com.mobilesco.mobilesco_back.modules.complemento.infrastructure.out.persistence.repositories.ProductoComplementoRepository;
import com.mobilesco.mobilesco_back.modules.shared.application.codes.CatalogCodeGenerator;
import com.mobilesco.mobilesco_back.modules.shared.application.exceptions.BadRequestException;
import com.mobilesco.mobilesco_back.modules.shared.application.exceptions.NotFoundException;

/**
 * Catálogo de complementos de producto: tipos (PALETA, ASIENTO...) y sus modelos. Los códigos entran al SKU,
 * así que no cambian si ya hay productos que los usan.
 */
@Service
public class ComplementoService {

    private final ComplementoTipoRepository tipoRepository;
    private final ComplementoModeloRepository modeloRepository;
    private final ProductoComplementoRepository productoComplementoRepository;

    public ComplementoService(ComplementoTipoRepository tipoRepository, ComplementoModeloRepository modeloRepository,
            ProductoComplementoRepository productoComplementoRepository) {
        this.tipoRepository = tipoRepository;
        this.modeloRepository = modeloRepository;
        this.productoComplementoRepository = productoComplementoRepository;
    }

    // ---- Tipos ----

    @Transactional(readOnly = true)
    public List<ComplementoTipoResponseDTO> listarTipos() {
        return tipoRepository.findAllByOrderByOrdenAscIdAsc().stream().map(this::aRespuesta).toList();
    }

    @Transactional(readOnly = true)
    public ComplementoTipoResponseDTO obtenerTipo(Long id) {
        return aRespuesta(buscarTipo(id));
    }

    @Transactional
    public synchronized ComplementoTipoResponseDTO crearTipo(ComplementoTipoRequestDTO dto) {
        String nombre = nombre(dto.getNombre());
        String codigo = codigo(dto.getCodigo());
        if (codigo == null) {
            codigo = CatalogCodeGenerator.generate(nombre,
                    tipoRepository.findAll().stream().map(ComplementoTipoModel::getCodigo).toList());
        }
        validarTipo(codigo, nombre, null);
        int orden = dto.getOrden() != null ? dto.getOrden()
                : tipoRepository.findAll().stream().mapToInt(ComplementoTipoModel::getOrden).max().orElse(0) + 1;
        ComplementoTipoModel tipo = ComplementoTipoModel.builder().codigo(codigo).nombre(nombre).orden(orden).build();
        return aRespuesta(tipoRepository.save(tipo));
    }

    @Transactional
    public ComplementoTipoResponseDTO actualizarTipo(Long id, ComplementoTipoRequestDTO dto) {
        ComplementoTipoModel tipo = buscarTipo(id);
        String nombre = nombre(dto.getNombre());
        String codigo = codigo(dto.getCodigo());
        if (codigo == null) codigo = tipo.getCodigo();
        validarTipo(codigo, nombre, id);
        tipo.setCodigo(codigo);
        tipo.setNombre(nombre);
        if (dto.getOrden() != null) tipo.setOrden(dto.getOrden());
        return aRespuesta(tipoRepository.save(tipo));
    }

    @Transactional
    public ComplementoTipoResponseDTO cambiarEstadoTipo(Long id, boolean activo) {
        ComplementoTipoModel tipo = buscarTipo(id);
        tipo.setActivo(activo);
        return aRespuesta(tipoRepository.save(tipo));
    }

    @Transactional
    public void eliminarTipo(Long id) {
        ComplementoTipoModel tipo = buscarTipo(id);
        if (modeloRepository.countByTipoId(id) > 0) {
            throw new BadRequestException("No se puede eliminar: el tipo tiene modelos. Desactívalo.");
        }
        tipoRepository.delete(tipo);
    }

    // ---- Modelos ----

    @Transactional(readOnly = true)
    public List<ComplementoModeloResponseDTO> listarModelos() {
        return modeloRepository.findAllByOrderByTipoOrdenAscNombreAsc().stream().map(this::aRespuesta).toList();
    }

    @Transactional(readOnly = true)
    public List<ComplementoModeloResponseDTO> listarModelosActivos() {
        return modeloRepository.findByActivoTrueAndTipoActivoTrueOrderByTipoOrdenAscNombreAsc().stream()
                .map(this::aRespuesta).toList();
    }

    @Transactional(readOnly = true)
    public ComplementoModeloResponseDTO obtenerModelo(Long id) {
        return aRespuesta(buscarModelo(id));
    }

    @Transactional
    public synchronized ComplementoModeloResponseDTO crearModelo(ComplementoModeloRequestDTO dto) {
        if (dto.getTipoId() == null) throw new BadRequestException("Elige el tipo de complemento.");
        ComplementoTipoModel tipo = buscarTipo(dto.getTipoId());
        String nombre = nombre(dto.getNombre());
        String codigo = codigo(dto.getCodigo());
        if (codigo == null) {
            codigo = CatalogCodeGenerator.generate(nombre,
                    modeloRepository.findAll().stream().map(ComplementoModeloModel::getCodigo).toList());
        }
        validarModelo(tipo.getId(), codigo, nombre, null);
        ComplementoModeloModel modelo = ComplementoModeloModel.builder()
                .tipo(tipo).codigo(codigo).nombre(nombre).descripcion(descripcion(dto.getDescripcion())).build();
        return aRespuesta(modeloRepository.save(modelo));
    }

    @Transactional
    public ComplementoModeloResponseDTO actualizarModelo(Long id, ComplementoModeloRequestDTO dto) {
        ComplementoModeloModel modelo = buscarModelo(id);
        boolean enUso = productoComplementoRepository.countByModeloId(id) > 0;
        ComplementoTipoModel tipo = dto.getTipoId() == null ? modelo.getTipo() : buscarTipo(dto.getTipoId());
        String nombre = nombre(dto.getNombre());
        String codigo = codigo(dto.getCodigo());
        if (codigo == null) codigo = modelo.getCodigo();
        if (enUso && !codigo.equalsIgnoreCase(modelo.getCodigo())) {
            throw new BadRequestException("No se puede cambiar el código: ya hay productos con este complemento en su SKU.");
        }
        if (enUso && !tipo.getId().equals(modelo.getTipo().getId())) {
            throw new BadRequestException("No se puede cambiar el tipo: ya hay productos con este complemento.");
        }
        validarModelo(tipo.getId(), codigo, nombre, id);
        modelo.setTipo(tipo);
        modelo.setCodigo(codigo);
        modelo.setNombre(nombre);
        modelo.setDescripcion(descripcion(dto.getDescripcion()));
        return aRespuesta(modeloRepository.save(modelo));
    }

    @Transactional
    public ComplementoModeloResponseDTO cambiarEstadoModelo(Long id, boolean activo) {
        ComplementoModeloModel modelo = buscarModelo(id);
        modelo.setActivo(activo);
        return aRespuesta(modeloRepository.save(modelo));
    }

    @Transactional
    public void eliminarModelo(Long id) {
        ComplementoModeloModel modelo = buscarModelo(id);
        if (productoComplementoRepository.countByModeloId(id) > 0) {
            throw new BadRequestException("No se puede eliminar: hay productos con este complemento. Desactívalo.");
        }
        modeloRepository.delete(modelo);
    }

    public ComplementoTipoModel buscarTipo(Long id) {
        return tipoRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Tipo de complemento no encontrado con ID: " + id));
    }

    public ComplementoModeloModel buscarModelo(Long id) {
        return modeloRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Complemento no encontrado con ID: " + id));
    }

    private void validarTipo(String codigo, String nombre, Long idActual) {
        tipoRepository.findByCodigoIgnoreCase(codigo).filter(otro -> !otro.getId().equals(idActual))
                .ifPresent(otro -> { throw new BadRequestException("Ya existe un tipo de complemento con el código " + codigo); });
        tipoRepository.findByNombreIgnoreCase(nombre).filter(otro -> !otro.getId().equals(idActual))
                .ifPresent(otro -> { throw new BadRequestException("Ya existe un tipo de complemento llamado " + nombre); });
    }

    private void validarModelo(Long tipoId, String codigo, String nombre, Long idActual) {
        modeloRepository.findByCodigoIgnoreCase(codigo).filter(otro -> !otro.getId().equals(idActual))
                .ifPresent(otro -> { throw new BadRequestException("Ya existe un complemento con el código " + codigo); });
        modeloRepository.findByTipoIdAndNombreIgnoreCase(tipoId, nombre).filter(otro -> !otro.getId().equals(idActual))
                .ifPresent(otro -> { throw new BadRequestException("Ya existe un complemento de ese tipo llamado " + nombre); });
    }

    private String nombre(String valor) {
        String limpio = valor == null ? "" : valor.trim().replaceAll("\\s+", " ").toUpperCase(Locale.ROOT);
        if (limpio.isEmpty()) throw new BadRequestException("El nombre es obligatorio");
        return limpio;
    }

    private String codigo(String valor) {
        return valor == null || valor.isBlank() ? null : valor.trim().toUpperCase(Locale.ROOT);
    }

    private String descripcion(String valor) {
        return valor == null || valor.isBlank() ? null : valor.trim();
    }

    private ComplementoTipoResponseDTO aRespuesta(ComplementoTipoModel tipo) {
        return ComplementoTipoResponseDTO.builder()
                .id(tipo.getId()).codigo(tipo.getCodigo()).nombre(tipo.getNombre()).orden(tipo.getOrden())
                .activo(tipo.getActivo())
                .modelos(modeloRepository.countByTipoId(tipo.getId()))
                .productos(productoComplementoRepository.countByTipoId(tipo.getId()))
                .build();
    }

    private ComplementoModeloResponseDTO aRespuesta(ComplementoModeloModel modelo) {
        return ComplementoModeloResponseDTO.builder()
                .id(modelo.getId())
                .tipoId(modelo.getTipo().getId()).tipoNombre(modelo.getTipo().getNombre()).tipoCodigo(modelo.getTipo().getCodigo())
                .codigo(modelo.getCodigo()).nombre(modelo.getNombre()).descripcion(modelo.getDescripcion())
                .activo(modelo.getActivo())
                .productos(productoComplementoRepository.countByModeloId(modelo.getId()))
                .build();
    }
}
