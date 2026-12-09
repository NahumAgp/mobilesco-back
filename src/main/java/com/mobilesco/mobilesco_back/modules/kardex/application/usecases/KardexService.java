package com.mobilesco.mobilesco_back.modules.kardex.application.usecases;

import com.mobilesco.mobilesco_back.modules.shared.application.costos.CostoDecimal;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.mobilesco.mobilesco_back.dto.common.PageResponseDTO;
import com.mobilesco.mobilesco_back.modules.kardex.infrastructure.in.api.dtos.MovimientoInsumoResponseDTO;
import com.mobilesco.mobilesco_back.modules.kardex.infrastructure.in.api.dtos.PrecioHistoricoInsumoDTO;
import com.mobilesco.mobilesco_back.modules.shared.application.exceptions.ResourceNotFoundException;
import com.mobilesco.mobilesco_back.modules.shared.application.exceptions.ValidationException;
import com.mobilesco.mobilesco_back.modules.compra.domain.models.CompraModel;
import com.mobilesco.mobilesco_back.modules.compra.infrastructure.out.persistence.repositories.CompraRepository;
import com.mobilesco.mobilesco_back.modules.compra.infrastructure.out.persistence.repositories.DetalleCompraRepository;
import com.mobilesco.mobilesco_back.modules.insumo.domain.models.CostoCotizacionCalculo;
import com.mobilesco.mobilesco_back.modules.insumo.domain.models.InsumoModel;
import com.mobilesco.mobilesco_back.modules.kardex.domain.models.MovimientoInsumoModel;
import com.mobilesco.mobilesco_back.modules.insumo.infrastructure.out.persistence.repositories.InsumoRepository;
import com.mobilesco.mobilesco_back.modules.kardex.infrastructure.out.persistence.repositories.KardexRepository;
import com.mobilesco.mobilesco_back.modules.proveedor.domain.models.ProveedorModel;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
@RequiredArgsConstructor
public class KardexService {

    private final KardexRepository kardexRepository;

    @Transactional(readOnly = true)
    public Optional<MovimientoInsumoModel> buscarEntradaCompraPorRecepcion(
            Long compraId, Long insumoId, String recepcionId) {
        return kardexRepository.findByCompraIdAndInsumoIdAndRecepcionIdAndConcepto(
                compraId, insumoId, recepcionId, "COMPRA");
    }
    private final InsumoRepository insumoRepository;
    private final CompraRepository compraRepository;
    private final DetalleCompraRepository detalleCompraRepository;

    @Transactional(readOnly = true)
    public List<PrecioHistoricoInsumoDTO> obtenerHistorialPrecios(Long insumoId) {
        if (!insumoRepository.existsById(insumoId)) {
            throw new ResourceNotFoundException("Insumo no encontrado");
        }
        List<PrecioHistoricoInsumoDTO> precios = new ArrayList<>();
        detalleCompraRepository.findHistorialPreciosPorInsumo(insumoId).forEach(detalle -> {
            Double precio = detalle.getCostoPorUnidadConsumo();
            if (precio != null && Double.isFinite(precio) && precio > 0) {
                precios.add(new PrecioHistoricoInsumoDTO(
                        detalle.getCompra().getFechaCompra().atStartOfDay(),
                        precio,
                        "COMPRA",
                        detalle.getCompra().getFolio()));
            }
        });
        kardexRepository.findEntradasConPrecioPropio(insumoId).forEach(movimiento -> {
            Double precio = movimiento.getCostoUnitario();
            if (precio != null && Double.isFinite(precio) && precio > 0) {
                precios.add(new PrecioHistoricoInsumoDTO(
                        movimiento.getFecha(), precio, movimiento.getConcepto(), movimiento.getReferencia()));
            }
        });
        precios.sort(Comparator.comparing(PrecioHistoricoInsumoDTO::fecha));
        return precios;
    }

    /**
     * REGISTRAR una entrada por compra
     */
    @Transactional
    public MovimientoInsumoResponseDTO registrarEntradaCompra(
            Long insumoId, 
            Double cantidad, 
            Double costoUnitario,
            String documento,
            Long compraId,
            String observaciones,
            Double stockAnterior,
            Double stockNuevo) {
        return registrarEntradaCompra(insumoId, cantidad, costoUnitario, documento, compraId,
                observaciones, stockAnterior, stockNuevo, null, null, null);
    }

    @Transactional
    public MovimientoInsumoResponseDTO registrarEntradaCompra(
            Long insumoId,
            Double cantidad,
            Double costoUnitario,
            String documento,
            Long compraId,
            String observaciones,
            Double stockAnterior,
            Double stockNuevo,
            String entregadoPor,
            String recibidoPor,
            String recepcionId) {
        
        log.info("Registrando entrada por compra - Insumo ID: {}, Cantidad: {}", insumoId, cantidad);
        
        InsumoModel insumo = insumoRepository.findById(insumoId)
                .orElseThrow(() -> new ResourceNotFoundException("Insumo no encontrado"));
        insumo.exigirInsumoDirecto();

        Double stockAnteriorSeguro = stockAnterior != null ? stockAnterior : 0.0;
        Double stockNuevoSeguro = stockNuevo != null ? stockNuevo : stockAnteriorSeguro + cantidad;
        Double costoTotal = CostoDecimal.de(cantidad).multiply(CostoDecimal.de(costoUnitario)).doubleValue();
        
        MovimientoInsumoModel movimiento = MovimientoInsumoModel.builder()
                .insumo(insumo)
                .fecha(LocalDateTime.now())
                .tipo("ENTRADA")
                .concepto("COMPRA")
                .cantidad(cantidad)
                .costoUnitario(costoUnitario)
                .costoTotal(costoTotal)
                .documento(documento)
                .referencia("Compra #" + compraId)
                .observaciones(observaciones)
                .stockAnterior(stockAnteriorSeguro)
                .stockNuevo(stockNuevoSeguro)
                .compraId(compraId)
                .entregadoPor(entregadoPor)
                .recibidoPor(recibidoPor)
                .recepcionId(recepcionId)
                .build();
        
        MovimientoInsumoModel saved = kardexRepository.save(movimiento);
        log.info("Movimiento registrado con ID: {}", saved.getId());
        recalcularCostoCotizacion(insumo);
        
        return mapToResponseDTO(saved);
    }

    /**
     * REGISTRAR una salida por producción
     */
    @Transactional
    public MovimientoInsumoResponseDTO registrarSalidaProduccion(
            Long insumoId,
            Double cantidad,
            Double costoUnitario,
            Long produccionId,
            String folioProduccion,
            String observaciones,
            Double stockAnterior,
            Double stockNuevo) {
        return registrarSalidaProduccion(insumoId, cantidad, costoUnitario, produccionId,
                folioProduccion, observaciones, stockAnterior, stockNuevo, null);
    }

    @Transactional
    public MovimientoInsumoResponseDTO registrarSalidaProduccion(
            Long insumoId, Double cantidad, Double costoUnitario, Long produccionId,
            String folioProduccion, String observaciones, Double stockAnterior,
            Double stockNuevo, Long salidaInsumoId) {
        
        log.info("Registrando salida por producción - Insumo ID: {}, Cantidad: {}", insumoId, cantidad);
        
        InsumoModel insumo = insumoRepository.findById(insumoId)
                .orElseThrow(() -> new ResourceNotFoundException("Insumo no encontrado"));
        insumo.exigirInsumoDirecto();

        Double stockAnteriorSeguro = stockAnterior != null ? stockAnterior : 0.0;
        Double stockNuevoSeguro = stockNuevo != null ? stockNuevo : stockAnteriorSeguro - cantidad;
        if (stockNuevoSeguro < 0) {
            throw new ValidationException(String.format(
                "Stock insuficiente. Actual: %.2f %s, requerido: %.2f %s",
                stockAnteriorSeguro, insumo.getUnidadMedida().getSimbolo(),
                cantidad, insumo.getUnidadMedida().getSimbolo()));
        }

        Double costoTotal = CostoDecimal.de(cantidad).multiply(CostoDecimal.de(costoUnitario)).doubleValue();
        
        MovimientoInsumoModel movimiento = MovimientoInsumoModel.builder()
                .insumo(insumo)
                .fecha(LocalDateTime.now())
                .tipo("SALIDA")
                .concepto("PRODUCCION")
                .cantidad(cantidad)
                .costoUnitario(costoUnitario)
                .costoTotal(costoTotal)
                .documento(folioProduccion)
                .referencia(folioProduccion == null ? "Producción #" + produccionId : folioProduccion)
                .observaciones(observaciones)
                .stockAnterior(stockAnteriorSeguro)
                .stockNuevo(stockNuevoSeguro)
                .produccionId(produccionId)
                .salidaInsumoId(salidaInsumoId)
                .build();
        
        MovimientoInsumoModel saved = kardexRepository.save(movimiento);
        log.info("Movimiento registrado con ID: {}", saved.getId());
        
        return mapToResponseDTO(saved);
    }

    @Transactional
    public MovimientoInsumoResponseDTO registrarSalidaAlmacen(
            Long insumoId, Double cantidad, Double costoUnitario, Long salidaInsumoId,
            String observaciones, Double stockAnterior, Double stockNuevo) {
        InsumoModel insumo = insumoRepository.findById(insumoId)
                .orElseThrow(() -> new ResourceNotFoundException("Insumo no encontrado"));
        insumo.exigirInsumoDirecto();
        if (cantidad == null || !Double.isFinite(cantidad) || cantidad <= 0
                || stockAnterior == null || stockNuevo == null
                || !Double.isFinite(stockAnterior) || !Double.isFinite(stockNuevo)
                || Math.abs(stockAnterior - cantidad - stockNuevo) > 0.000001) {
            throw new ValidationException("La salida de almacén tiene un saldo o cantidad inválidos");
        }
        double costo = costoUnitario == null ? 0.0 : costoUnitario;
        MovimientoInsumoModel movimiento = MovimientoInsumoModel.builder()
                .insumo(insumo).fecha(LocalDateTime.now()).tipo("SALIDA")
                .concepto("SALIDA_ALMACEN").cantidad(cantidad).costoUnitario(costo)
                .costoTotal(CostoDecimal.de(cantidad).multiply(CostoDecimal.de(costo)).doubleValue())
                .referencia("Salida #" + salidaInsumoId).observaciones(observaciones)
                .stockAnterior(stockAnterior).stockNuevo(stockNuevo)
                .salidaInsumoId(salidaInsumoId).build();
        return mapToResponseDTO(kardexRepository.save(movimiento));
    }

    @Transactional
    public MovimientoInsumoResponseDTO registrarReversaSalida(
            Long insumoId,
            Double cantidad,
            Double costoUnitario,
            Long salidaInsumoId,
            String observaciones,
            Double stockAnterior,
            Double stockNuevo,
            String usuario) {

        log.info("Registrando reversa de salida - Insumo ID: {}, Salida ID: {}, Cantidad: {}",
                insumoId, salidaInsumoId, cantidad);

        InsumoModel insumo = insumoRepository.findById(insumoId)
                .orElseThrow(() -> new ResourceNotFoundException("Insumo no encontrado"));
        insumo.exigirInsumoDirecto();

        Double cantidadSegura = cantidad != null ? cantidad : 0.0;
        Double costoSeguro = costoUnitario != null ? costoUnitario : 0.0;
        Double stockAnteriorSeguro = stockAnterior != null ? stockAnterior : 0.0;
        Double stockNuevoSeguro = stockNuevo != null ? stockNuevo : stockAnteriorSeguro + cantidadSegura;

        MovimientoInsumoModel movimiento = MovimientoInsumoModel.builder()
                .insumo(insumo)
                .fecha(LocalDateTime.now())
                .tipo("ENTRADA")
                .concepto("DEVOLUCION")
                .cantidad(cantidadSegura)
                .costoUnitario(costoSeguro)
                .costoTotal(cantidadSegura * costoSeguro)
                .referencia("Reversa salida #" + salidaInsumoId)
                .observaciones(observaciones)
                .stockAnterior(stockAnteriorSeguro)
                .stockNuevo(stockNuevoSeguro)
                .usuario(usuario)
                .salidaInsumoId(salidaInsumoId)
                .build();

        MovimientoInsumoModel saved = kardexRepository.save(movimiento);
        log.info("Reversa de salida registrada con ID: {}", saved.getId());

        return mapToResponseDTO(saved);
    }

    /**
     * El costo de cotizacion se calcula con las entradas por compra del kardex;
     * los ajustes y devoluciones no participan porque no traen un precio propio.
     */
    @Transactional
    public void recalcularCostoCotizacion(InsumoModel insumo) {
        if (insumo == null || insumo.isConjunto() || insumo.getId() == null) return;
        List<CostoCotizacionCalculo.EntradaCompra> entradas = kardexRepository.findEntradasCompra(insumo.getId()).stream()
                .map(m -> new CostoCotizacionCalculo.EntradaCompra(
                        m.getId(), m.getFecha(),
                        m.getCantidad() == null ? 0 : m.getCantidad(),
                        m.getCostoUnitario() == null ? 0 : m.getCostoUnitario()))
                .toList();
        CostoCotizacionCalculo.Resultado resultado = CostoCotizacionCalculo.calcular(entradas, LocalDateTime.now());
        if (resultado == null) return;
        insumo.aplicarCostoCalculado(resultado);
        insumoRepository.save(insumo);
    }

    /**
     * REGISTRAR un ajuste manual
     */
    @Transactional
    public MovimientoInsumoResponseDTO registrarAjuste(
            Long insumoId,
            Double stockAnterior,
            Double nuevoStock,
            String motivo,
            String usuario) {
        
        log.info("Registrando ajuste manual - Insumo ID: {}, Nuevo stock: {}", insumoId, nuevoStock);
        
        InsumoModel insumo = insumoRepository.findById(insumoId)
                .orElseThrow(() -> new ResourceNotFoundException("Insumo no encontrado"));
        insumo.exigirInsumoDirecto();

        Double stockAnteriorSeguro = stockAnterior != null ? stockAnterior : 0.0;
        Double nuevoStockSeguro = nuevoStock != null ? nuevoStock : stockAnteriorSeguro;
        Double diferencia = nuevoStockSeguro - stockAnteriorSeguro;

        if (diferencia == 0) {
            throw new ValidationException("El nuevo stock es igual al actual. No hay cambio.");
        }

        String tipo = diferencia > 0 ? "ENTRADA" : "SALIDA";
        Double cantidad = Math.abs(diferencia);

        // Obtener último costo para el ajuste
        MovimientoInsumoModel ultimoMovimiento = kardexRepository.findUltimoMovimientoByInsumo(insumoId);
        Double costoUnitario = ultimoMovimiento != null ? ultimoMovimiento.getCostoUnitario() : 0.0;
        Double costoTotal = CostoDecimal.de(cantidad).multiply(CostoDecimal.de(costoUnitario)).doubleValue();
        
        MovimientoInsumoModel movimiento = MovimientoInsumoModel.builder()
                .insumo(insumo)
                .fecha(LocalDateTime.now())
                .tipo(tipo)
                .concepto("AJUSTE")
                .cantidad(cantidad)
                .costoUnitario(costoUnitario)
                .costoTotal(costoTotal)
                .observaciones("Ajuste manual: " + motivo)
                .stockAnterior(stockAnteriorSeguro)
                .stockNuevo(nuevoStockSeguro)
                .usuario(usuario)
                .build();
        
        MovimientoInsumoModel saved = kardexRepository.save(movimiento);
        log.info("Ajuste registrado con ID: {}", saved.getId());
        
        return mapToResponseDTO(saved);
    }

    /**
     * OBTENER historial de un insumo
     */
    @Transactional(readOnly = true)
    public List<MovimientoInsumoResponseDTO> obtenerHistorialPorInsumo(Long insumoId) {
        if (!insumoRepository.existsById(insumoId)) {
            throw new ResourceNotFoundException("Insumo no encontrado");
        }
        
        return kardexRepository.findByInsumoIdOrderByFechaDesc(insumoId)
                .stream()
                .map(this::mapToResponseDTO)
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public PageResponseDTO<MovimientoInsumoResponseDTO> obtenerHistorialPorInsumoPaginado(
            Long insumoId,
            LocalDateTime fechaInicio,
            LocalDateTime fechaFin,
            Pageable pageable) {
        if (!insumoRepository.existsById(insumoId)) {
            throw new ResourceNotFoundException("Insumo no encontrado");
        }

        Page<MovimientoInsumoModel> movimientos = fechaInicio != null && fechaFin != null
                ? kardexRepository.findByInsumoIdAndFechaBetween(insumoId, fechaInicio, fechaFin, pageable)
                : kardexRepository.findByInsumoId(insumoId, pageable);

        Page<MovimientoInsumoResponseDTO> page = movimientos
                .map(this::mapToResponseDTO);

        return new PageResponseDTO<>(
                page.getContent(),
                page.getNumber(),
                page.getSize(),
                page.getTotalElements(),
                page.getTotalPages()
        );
    }

    /**
     * OBTENER movimientos por período
     */
    @Transactional(readOnly = true)
    public List<MovimientoInsumoResponseDTO> obtenerMovimientosPorPeriodo(
            LocalDateTime fechaInicio, 
            LocalDateTime fechaFin) {
        return kardexRepository.findByFechaBetweenOrderByFechaDesc(fechaInicio, fechaFin)
                .stream()
                .map(this::mapToResponseDTO)
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public PageResponseDTO<MovimientoInsumoResponseDTO> obtenerMovimientosPorPeriodoPaginado(
            LocalDateTime fechaInicio,
            LocalDateTime fechaFin,
            Pageable pageable) {
        Page<MovimientoInsumoResponseDTO> page = kardexRepository.findByFechaBetween(fechaInicio, fechaFin, pageable)
                .map(this::mapToResponseDTO);

        return new PageResponseDTO<>(
                page.getContent(),
                page.getNumber(),
                page.getSize(),
                page.getTotalElements(),
                page.getTotalPages()
        );
    }

    /**
     * OBTENER movimientos de una compra
     */
    @Transactional(readOnly = true)
    public List<MovimientoInsumoResponseDTO> obtenerMovimientosPorCompra(Long compraId) {
        return kardexRepository.findByCompraIdOrderByFechaDescIdDesc(compraId)
                .stream()
                .map(this::mapToResponseDTO)
                .collect(Collectors.toList());
    }

    /**
     * CALCULAR costo promedio de un insumo
     */
    @Transactional(readOnly = true)
    public Double calcularCostoPromedio(Long insumoId) {
        Double costoPromedio = kardexRepository.calcularCostoPromedio(insumoId);
        return costoPromedio != null ? costoPromedio : 0.0;
    }

    /**
     * CALCULAR consumo en período
     */
    @Transactional(readOnly = true)
    public Double calcularConsumoEnPeriodo(
            Long insumoId, 
            LocalDateTime fechaInicio, 
            LocalDateTime fechaFin) {
        return kardexRepository.consumoEnPeriodo(insumoId, fechaInicio, fechaFin);
    }

    private MovimientoInsumoResponseDTO mapToResponseDTO(MovimientoInsumoModel movimiento) {
        CompraModel compra = movimiento.getCompraId() != null
                ? compraRepository.findById(movimiento.getCompraId()).orElse(null)
                : null;
        ProveedorModel proveedor = compra != null ? compra.getProveedor() : null;

        return MovimientoInsumoResponseDTO.builder()
                .id(movimiento.getId())
                .insumoId(movimiento.getInsumo().getId())
                .insumoNombre(movimiento.getInsumo().getNombre())
                .insumoUnidad(movimiento.getInsumo().getUnidadMedida().getSimbolo())
                .fecha(movimiento.getFecha())
                .tipo(movimiento.getTipo())
                .concepto(movimiento.getConcepto())
                .cantidad(movimiento.getCantidad())
                .costoUnitario(movimiento.getCostoUnitario())
                .costoTotal(movimiento.getCostoTotal())
                .documento(movimiento.getDocumento())
                .referencia(movimiento.getReferencia())
                .observaciones(movimiento.getObservaciones())
                .stockAnterior(movimiento.getStockAnterior())
                .stockNuevo(movimiento.getStockNuevo())
                .usuario(movimiento.getUsuario())
                .entregadoPor(movimiento.getEntregadoPor())
                .recibidoPor(movimiento.getRecibidoPor())
                .recepcionId(movimiento.getRecepcionId())
                .compraId(movimiento.getCompraId())
                .proveedorId(proveedor != null ? proveedor.getId() : null)
                .proveedorNombre(obtenerNombreProveedor(proveedor))
                .produccionId(movimiento.getProduccionId())
                .salidaInsumoId(movimiento.getSalidaInsumoId())
                .ajusteId(movimiento.getAjusteId())
                .fechaRegistro(movimiento.getFechaRegistro())
                .build();
    }

    private String obtenerNombreProveedor(ProveedorModel proveedor) {
        if (proveedor == null) {
            return null;
        }

        if (proveedor.getRazonSocial() != null && !proveedor.getRazonSocial().isBlank()) {
            return proveedor.getRazonSocial();
        }

        return List.of(
                proveedor.getNombre(),
                proveedor.getApellidoPaterno(),
                proveedor.getApellidoMaterno()
        ).stream()
                .filter(valor -> valor != null && !valor.isBlank())
                .collect(Collectors.joining(" "));
    }
}
