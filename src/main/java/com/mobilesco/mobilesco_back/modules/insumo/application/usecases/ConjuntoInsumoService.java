package com.mobilesco.mobilesco_back.modules.insumo.application.usecases;

import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import lombok.RequiredArgsConstructor;
import com.mobilesco.mobilesco_back.modules.insumo.domain.models.*;
import com.mobilesco.mobilesco_back.modules.insumo.infrastructure.in.api.dtos.ConjuntoInsumoDTO;
import com.mobilesco.mobilesco_back.modules.insumo.infrastructure.out.persistence.repositories.InsumoRepository;
import com.mobilesco.mobilesco_back.modules.operacion.infrastructure.out.persistence.repositories.OperacionRepository;
import com.mobilesco.mobilesco_back.modules.unidadmedida.infrastructure.out.persistence.repositories.UnidadMedidaRepository;
import com.mobilesco.mobilesco_back.modules.shared.application.exceptions.ResourceNotFoundException;
import com.mobilesco.mobilesco_back.modules.shared.application.exceptions.ValidationException;

/**
 * Conjuntos de insumos y complementos fabricados (asiento, respaldo, paleta, cubierta...).
 * Un complemento lleva materiales con rendimiento y merma, y su propia mano de obra.
 */
@Service
@RequiredArgsConstructor
public class ConjuntoInsumoService {
    private final InsumoRepository insumoRepository;
    private final UnidadMedidaRepository unidadMedidaRepository;
    private final OperacionRepository operacionRepository;

    @Transactional(readOnly = true)
    public List<ConjuntoInsumoDTO> listar() {
        Map<Long, Long> productos = conteo(insumoRepository.contarProductosPorConjunto());
        Map<Long, Long> plantillas = conteo(insumoRepository.contarPlantillasPorConjunto());
        return insumoRepository.findByConjuntoTrueOrderByNombreAsc().stream()
                .map(c -> mapear(c, productos.getOrDefault(c.getId(), 0L), plantillas.getOrDefault(c.getId(), 0L)))
                .toList();
    }

    /** Desactivar solo si ningun producto ni plantilla lo usa; asi no se queda un costo huerfano. */
    @Transactional
    public ConjuntoInsumoDTO cambiarEstado(Long id, boolean activo) {
        InsumoModel conjunto = insumoRepository.findByIdForUpdate(id)
                .filter(InsumoModel::isConjunto)
                .orElseThrow(() -> new ResourceNotFoundException("Complemento no encontrado"));
        long productos = conteo(insumoRepository.contarProductosPorConjunto()).getOrDefault(id, 0L);
        long plantillas = conteo(insumoRepository.contarPlantillasPorConjunto()).getOrDefault(id, 0L);
        if (!activo && (productos > 0 || plantillas > 0)) {
            throw new ValidationException("No se puede desactivar: lo usan " + productos + " productos y "
                    + plantillas + " plantillas. Reemplazalo primero.");
        }
        conjunto.setActivo(activo);
        conjunto.setFechaActualizacion(java.time.LocalDateTime.now());
        return mapear(insumoRepository.saveAndFlush(conjunto), productos, plantillas);
    }

    private static Map<Long, Long> conteo(List<Object[]> filas) {
        Map<Long, Long> mapa = new HashMap<>();
        if (filas != null) filas.forEach(f -> mapa.put(((Number) f[0]).longValue(), ((Number) f[1]).longValue()));
        return mapa;
    }

    @Transactional
    public ConjuntoInsumoDTO guardar(Long id, ConjuntoInsumoDTO dto) {
        InsumoModel conjunto = id == null ? InsumoModel.builder().conjunto(true)
                .codigo("CON-" + UUID.randomUUID()).build()
                : insumoRepository.findByIdForUpdate(id)
                    .orElseThrow(() -> new ResourceNotFoundException("Conjunto no encontrado"));
        if (!conjunto.isConjunto()) throw new ValidationException("El registro no es un conjunto");
        if (id != null && !Objects.equals(dto.version(), conjunto.getVersion())) {
            throw new ValidationException("El conjunto cambio durante la edicion. Vuelve a abrirlo para actualizarlo.");
        }
        String nombre = dto.nombre() == null ? "" : dto.nombre().trim();
        if (nombre.isEmpty()) throw new ValidationException("Captura el nombre del conjunto");
        if (!nombre.equalsIgnoreCase(conjunto.getNombre()) && insumoRepository.existsByNombreIgnoreCase(nombre)) {
            throw new ValidationException("Ya existe un insumo o conjunto con ese nombre");
        }
        var unidad = unidadMedidaRepository.findById(dto.unidadMedidaId())
                .orElseThrow(() -> new ResourceNotFoundException("Unidad no encontrada"));
        if (!Boolean.TRUE.equals(unidad.getEstado())) throw new ValidationException("La unidad esta inactiva");
        if (dto.componentes() == null || dto.componentes().isEmpty()) throw new ValidationException("Agrega al menos un insumo");
        Map<Long, ComponenteInsumoModel> existentes = new HashMap<>();
        conjunto.getComponentes().forEach(c -> existentes.put(c.getInsumo().getId(), c));
        Set<Long> ids = new HashSet<>();
        for (var item : dto.componentes()) {
            if (item == null || item.insumoId() == null || !ids.add(item.insumoId())) {
                throw new ValidationException("No repitas insumos dentro del mismo conjunto; ajusta su cantidad");
            }
            var insumo = insumoRepository.findById(item.insumoId())
                    .orElseThrow(() -> new ResourceNotFoundException("Insumo no encontrado"));
            if (insumo.isConjunto()) throw new ValidationException("El despiece debe contener insumos directos");
            if (!Boolean.TRUE.equals(insumo.getActivo()) && !existentes.containsKey(insumo.getId())) {
                throw new ValidationException("El insumo " + insumo.getNombre() + " esta inactivo");
            }
            var componente = existentes.get(insumo.getId());
            if (componente == null) {
                componente = ComponenteInsumoModel.builder().conjunto(conjunto).insumo(insumo).build();
                conjunto.getComponentes().add(componente);
            }
            aplicarCantidad(componente, item, insumo.getNombre());
        }
        conjunto.getComponentes().removeIf(c -> !ids.contains(c.getInsumo().getId()));
        if (dto.operaciones() != null) aplicarOperaciones(conjunto, dto.operaciones());
        conjunto.setNombre(nombre);
        conjunto.setDescripcion(dto.descripcion());
        conjunto.setUnidadMedida(unidad);
        // Fuerza una nueva version tambien cuando solo cambia el despiece.
        conjunto.setFechaActualizacion(java.time.LocalDateTime.now());
        return mapear(insumoRepository.saveAndFlush(conjunto));
    }

    private static void aplicarCantidad(ComponenteInsumoModel componente, ConjuntoInsumoDTO.Componente item, String nombre) {
        Double consumo = item.consumo();
        Double rendimiento = item.rendimiento();
        Double merma = item.mermaPorcentaje();
        if (merma != null && (!Double.isFinite(merma) || merma < 0 || merma >= 100)) {
            throw new ValidationException("La merma de " + nombre + " debe estar entre 0 y 99.99%");
        }
        if (rendimiento != null && (!Double.isFinite(rendimiento) || rendimiento <= 0)) {
            throw new ValidationException("El rendimiento de " + nombre + " debe ser mayor a cero");
        }
        if (rendimiento != null && consumo == null) consumo = 1.0;
        double cantidad;
        if (consumo != null) {
            if (!Double.isFinite(consumo) || consumo <= 0) {
                throw new ValidationException("El consumo de " + nombre + " debe ser mayor a cero");
            }
            cantidad = ComponenteInsumoModel.cantidadEfectiva(consumo, rendimiento, merma);
        } else {
            if (item.cantidad() == null || !Double.isFinite(item.cantidad()) || item.cantidad() <= 0) {
                throw new ValidationException("La cantidad de cada componente debe ser mayor a cero");
            }
            cantidad = ComponenteInsumoModel.cantidadEfectiva(item.cantidad(), null, merma);
        }
        if (!Double.isFinite(cantidad) || cantidad <= 0) {
            throw new ValidationException("La cantidad de cada componente debe ser mayor a cero");
        }
        componente.setConsumo(consumo != null ? consumo : item.cantidad());
        componente.setRendimiento(rendimiento);
        componente.setMermaPorcentaje(merma != null && merma > 0 ? merma : null);
        componente.setCantidad(cantidad);
    }

    private void aplicarOperaciones(InsumoModel conjunto, List<ConjuntoInsumoDTO.Operacion> operaciones) {
        Map<Long, OperacionConjuntoModel> existentes = new HashMap<>();
        conjunto.getOperacionesConjunto().forEach(o -> existentes.put(o.getOperacion().getId(), o));
        Set<Long> ids = new HashSet<>();
        int orden = 1;
        for (var item : operaciones) {
            if (item == null || item.operacionId() == null || !ids.add(item.operacionId())) {
                throw new ValidationException("No repitas operaciones dentro del mismo complemento; ajusta sus veces");
            }
            if (item.cantidad() == null || !Double.isFinite(item.cantidad()) || item.cantidad() <= 0) {
                throw new ValidationException("Las veces de cada operacion deben ser mayores a cero");
            }
            if (item.tiempoMinutos() != null && (!Double.isFinite(item.tiempoMinutos()) || item.tiempoMinutos() < 0)) {
                throw new ValidationException("Los minutos de cada operacion no pueden ser negativos");
            }
            var registro = existentes.get(item.operacionId());
            if (registro == null) {
                var operacion = operacionRepository.findById(item.operacionId())
                        .orElseThrow(() -> new ResourceNotFoundException("Operacion no encontrada"));
                if (!Boolean.TRUE.equals(operacion.getActivo())) {
                    throw new ValidationException("La operacion " + operacion.getNombre() + " esta inactiva");
                }
                registro = OperacionConjuntoModel.builder().conjunto(conjunto).operacion(operacion).build();
                conjunto.getOperacionesConjunto().add(registro);
            }
            registro.setCantidad(item.cantidad());
            registro.setTiempoMinutos(item.tiempoMinutos());
            registro.setOrden(orden++);
        }
        conjunto.getOperacionesConjunto().removeIf(o -> !ids.contains(o.getOperacion().getId()));
    }

    public static ConjuntoInsumoDTO mapear(InsumoModel conjunto) {
        return mapear(conjunto, null, null);
    }

    public static ConjuntoInsumoDTO mapear(InsumoModel conjunto, Long productos, Long plantillas) {
        return new ConjuntoInsumoDTO(conjunto.getId(), conjunto.getNombre(), conjunto.getDescripcion(),
                conjunto.getUnidadMedida().getId(), conjunto.getUnidadMedida().getSimbolo(),
                conjunto.getCostoCotizacion(), conjunto.getVersion(), componentes(conjunto), operaciones(conjunto),
                conjunto.getCostoMaterialesConjunto(), conjunto.getCostoManoObraConjunto(),
                conjunto.getMinutosManoObraConjunto(), !Boolean.FALSE.equals(conjunto.getActivo()),
                productos, plantillas);
    }

    public static List<ConjuntoInsumoDTO.Componente> componentes(InsumoModel insumo) {
        if (!insumo.isConjunto()) return List.of();
        return insumo.getComponentes().stream().map(c -> new ConjuntoInsumoDTO.Componente(
                c.getInsumo().getId(), c.getInsumo().getNombre(), c.getInsumo().getUnidadMedida().getSimbolo(),
                c.getCantidad(), c.getInsumo().getCostoCotizacion(),
                c.getConsumo(), c.getRendimiento(), c.getMermaPorcentaje())).toList();
    }

    public static List<ConjuntoInsumoDTO.Operacion> operaciones(InsumoModel insumo) {
        if (!insumo.isConjunto() || insumo.getOperacionesConjunto() == null) return List.of();
        return insumo.getOperacionesConjunto().stream().map(o -> {
            var op = o.getOperacion();
            var centro = op.getCentroTrabajo();
            String area = centro != null && centro.getAreaTrabajo() != null ? centro.getAreaTrabajo().getNombre() : null;
            return new ConjuntoInsumoDTO.Operacion(op.getId(), op.getCodigo(), op.getNombre(), area,
                    o.getCantidad(), o.getTiempoMinutos(), op.getTiempoOperacion(), o.getCostoMinutoVigente(),
                    o.getMinutosTotales(), o.getImporte());
        }).toList();
    }
}
