package com.mobilesco.mobilesco_back.modules.compra.application.usecases;

import java.time.LocalDate;
import java.util.List;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.HashSet;
import java.util.Set;
import java.util.Comparator;
import java.util.stream.Collectors;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.mobilesco.mobilesco_back.modules.compra.infrastructure.in.api.dtos.CompraCreateDTO;
import com.mobilesco.mobilesco_back.modules.compra.infrastructure.in.api.dtos.CompraResponseDTO;
import com.mobilesco.mobilesco_back.modules.compra.infrastructure.in.api.dtos.CompraUpdateDTO;
import com.mobilesco.mobilesco_back.modules.compra.infrastructure.in.api.dtos.DetalleCompraCreateDTO;
import com.mobilesco.mobilesco_back.modules.compra.infrastructure.in.api.dtos.DetalleCompraResponseDTO;
import com.mobilesco.mobilesco_back.modules.compra.infrastructure.in.api.dtos.PrecioAnteriorCompraDTO;
import com.mobilesco.mobilesco_back.modules.shared.application.exceptions.ResourceNotFoundException;
import com.mobilesco.mobilesco_back.modules.shared.application.exceptions.ValidationException;
import com.mobilesco.mobilesco_back.modules.compra.domain.models.CompraModel;
import com.mobilesco.mobilesco_back.modules.compra.domain.models.ComprobanteCompraModel;
import com.mobilesco.mobilesco_back.modules.compra.domain.models.CuentaPorPagarModel;
import com.mobilesco.mobilesco_back.modules.compra.domain.models.DetalleCompraModel;
import com.mobilesco.mobilesco_back.modules.insumo.domain.models.InsumoModel;
import com.mobilesco.mobilesco_back.modules.kardex.application.usecases.KardexService;
import com.mobilesco.mobilesco_back.modules.proveedor.domain.models.ProveedorModel;
import com.mobilesco.mobilesco_back.modules.compra.infrastructure.out.persistence.repositories.CompraRepository;
import com.mobilesco.mobilesco_back.modules.compra.infrastructure.out.persistence.repositories.CuentaPorPagarRepository;
import com.mobilesco.mobilesco_back.modules.compra.infrastructure.out.persistence.repositories.DetalleCompraRepository;
import com.mobilesco.mobilesco_back.modules.insumo.infrastructure.out.persistence.repositories.InsumoRepository;
import com.mobilesco.mobilesco_back.modules.proveedor.infrastructure.out.persistence.repositories.ProveedorRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
@RequiredArgsConstructor
public class CompraService {

    private final CompraRepository compraRepository;
    private final ProveedorRepository proveedorRepository;
    private final InsumoRepository insumoRepository;
    private final DetalleCompraRepository detalleCompraRepository;
    private final CuentaPorPagarRepository cuentaPorPagarRepository;
    private final DetalleCompraService detalleCompraService;
    private final KardexService kardexService;
    private final ComprobanteCompraService comprobanteCompraService;
    private final CompraAutorNombreService compraAutorNombreService;

    @Transactional(readOnly = true)
    public Map<Long, PrecioAnteriorCompraDTO> obtenerPreciosAnteriores(Collection<Long> insumoIds) {
        Map<Long, PrecioAnteriorCompraDTO> precios = new LinkedHashMap<>();
        if (insumoIds == null || insumoIds.isEmpty()) return precios;
        for (Long insumoId : insumoIds.stream().filter(id -> id != null && id > 0).distinct().toList()) {
            List<DetalleCompraModel> ultimos = detalleCompraRepository.findPrecioAnteriorPorInsumo(insumoId, PageRequest.of(0, 1));
            if (ultimos.isEmpty()) continue;
            DetalleCompraModel detalle = ultimos.get(0);
            precios.put(insumoId, new PrecioAnteriorCompraDTO(
                    insumoId,
                    detalle.getInsumo().getNombre(),
                    detalle.getPrecioUnitario(),
                    detalle.getFactorConversion(),
                    detalle.getUnidadCompra().getSimbolo(),
                    detalle.getCompra().getFechaCompra()));
        }
        return precios;
    }

    /**
     * CREAR una nueva compra con sus detalles
     */
    @Transactional
    public CompraResponseDTO crear(CompraCreateDTO dto) {
        log.info("Creando nueva compra - Folio: {}, Proveedor ID: {}", dto.getFolio(), dto.getProveedorId());
        
        // Validar proveedor
        ProveedorModel proveedor = proveedorRepository.findById(dto.getProveedorId())
                .orElseThrow(() -> new ResourceNotFoundException("Proveedor no encontrado con id: " + dto.getProveedorId()));
        
        if (!proveedor.getActivo()) {
            throw new ValidationException("El proveedor está inactivo: " + proveedor.getNombre());
        }
        
        // Validar que haya detalles
        if (dto.getDetalles() == null || dto.getDetalles().isEmpty()) {
            throw new ValidationException("La compra debe tener al menos un detalle");
        }
        Set<Long> insumos = new HashSet<>();
        for (DetalleCompraCreateDTO detalle : dto.getDetalles()) {
            if (detalle == null || detalle.getInsumoId() == null) {
                throw new ValidationException("Cada detalle debe indicar un insumo");
            }
            if (!insumos.add(detalle.getInsumoId())) {
                throw new ValidationException("Un insumo no puede repetirse en la misma compra");
            }
        }
        ComprobanteCompraModel comprobante = comprobanteCompraService.exigirDisponible(
                dto.getComprobanteId(), obtenerUsuarioAutenticado());
        
        // Crear compra
        CompraModel compra = CompraModel.builder()
                .folio(dto.getFolio())
                .fechaCompra(dto.getFechaCompra() != null ? dto.getFechaCompra() : LocalDate.now())
                .fechaRecepcion(dto.getFechaRecepcion())
                .proveedor(proveedor)
                .tipoDocumento(dto.getTipoDocumento())
                .numeroDocumento(dto.getNumeroDocumento())
                .metodoPago(normalizarTexto(dto.getMetodoPago()))
                .subtotal(0.0)
                .impuesto(0.0)
                .total(0.0)
                .observaciones(dto.getObservaciones())
                .realizadoPor(obtenerUsuarioAutenticado())
                .estado("PENDIENTE")
                .activo(true)
                .build();
        
        CompraModel savedCompra = compraRepository.save(compra);
        comprobanteCompraService.vincular(comprobante, savedCompra);
        compraRepository.save(savedCompra);
        log.info("Compra creada con ID: {}", savedCompra.getId());
        actualizarUltimoContactoProveedor(savedCompra.getProveedor());
        
        // Procesar detalles
        double subtotalCalculado = 0;
        
        for (DetalleCompraCreateDTO detalleDTO : dto.getDetalles()) {
            try {
                DetalleCompraResponseDTO detalleCreado = detalleCompraService.crear(savedCompra.getId(), detalleDTO);
                subtotalCalculado += detalleCreado.getSubtotal();
                validarImporteNoNegativoFinito(subtotalCalculado, "subtotal");
            } catch (Exception e) {
                log.error("Error al crear detalle: {}", e.getMessage());
                throw new ValidationException("Error al crear detalle: " + e.getMessage());
            }
        }
        
        double impuesto = dto.getImpuesto() != null ? dto.getImpuesto() : 0.0;
        validarImporteNoNegativoFinito(impuesto, "impuesto");
        double total = subtotalCalculado + impuesto;
        validarImporteNoNegativoFinito(total, "total");
        savedCompra.setSubtotal(redondear(subtotalCalculado));
        savedCompra.setImpuesto(redondear(impuesto));
        savedCompra.setTotal(redondear(total));
        compraRepository.save(savedCompra);

        sincronizarCuentaPorPagar(savedCompra);
        
        return mapToResponseDTO(savedCompra);
    }

    /**
     * REGISTRAR una compra directa a partir de una factura CFDI ya conciliada. La compra queda
     * PENDIENTE de recepción: el stock sólo cambia cuando almacén confirma la entrada.
     */
    @Transactional
    public CompraModel registrarDesdeFactura(CompraDesdeFacturaCommand comando) {
        ProveedorModel proveedor = comando.proveedor();
        if (proveedor == null || !Boolean.TRUE.equals(proveedor.getActivo())) {
            throw new ValidationException("El proveedor de la factura no está activo");
        }
        String metodoPago = normalizarTexto(comando.metodoPago());
        if (metodoPago == null) {
            throw new ValidationException("Debe indicar el método de pago");
        }
        if (comando.partidas() == null || comando.partidas().isEmpty()) {
            throw new ValidationException("La factura no tiene partidas de inventario para registrar");
        }
        Set<Long> insumos = new HashSet<>();
        for (CompraDesdeFacturaCommand.Partida partida : comando.partidas()) {
            if (!insumos.add(partida.insumo().getId())) {
                throw new ValidationException("Un insumo no puede repetirse en la misma compra");
            }
            if (!(partida.cantidad() > 0) || !Double.isFinite(partida.cantidad())
                    || !(partida.factorConversion() > 0) || !Double.isFinite(partida.factorConversion())
                    || !(partida.precioUnitario() >= 0) || !Double.isFinite(partida.precioUnitario())) {
                throw new ValidationException("La partida de " + partida.insumo().getNombre() + " tiene cantidades o precio inválidos");
            }
        }
        validarImporteNoNegativoFinito(comando.impuesto(), "impuesto");

        CompraModel compra = compraRepository.save(CompraModel.builder()
                .folio(comando.folio())
                .fechaCompra(comando.fechaCompra() != null ? comando.fechaCompra() : LocalDate.now())
                .proveedor(proveedor)
                .tipoDocumento("FACTURA")
                .numeroDocumento(comando.numeroDocumento())
                .metodoPago(metodoPago)
                .subtotal(0.0)
                .impuesto(0.0)
                .total(0.0)
                .observaciones(comando.observaciones())
                .realizadoPor(obtenerUsuarioAutenticado())
                .estado("PENDIENTE")
                .activo(true)
                .build());

        double subtotal = 0;
        for (CompraDesdeFacturaCommand.Partida partida : comando.partidas()) {
            DetalleCompraModel detalle = DetalleCompraModel.builder()
                    .compra(compra)
                    .insumo(partida.insumo())
                    .unidadCompra(partida.unidadCompra())
                    .cantidad(partida.cantidad())
                    .factorConversion(partida.factorConversion())
                    .precioUnitario(partida.precioUnitario())
                    .cantidadRecibida(0.0)
                    .subtotal(redondear(partida.subtotal()))
                    .observaciones(partida.observaciones())
                    .build();
            compra.getDetalles().add(detalleCompraRepository.save(detalle));
            subtotal += detalle.getSubtotal();
        }
        double total = subtotal + comando.impuesto();
        validarImporteNoNegativoFinito(total, "total");
        compra.setSubtotal(redondear(subtotal));
        compra.setImpuesto(redondear(comando.impuesto()));
        compra.setTotal(redondear(total));
        CompraModel guardada = compraRepository.save(compra);
        sincronizarCuentaPorPagar(guardada);
        actualizarUltimoContactoProveedor(proveedor);
        log.info("Compra {} registrada desde factura {}", guardada.getId(), comando.numeroDocumento());
        return guardada;
    }

    /**
     * ACTUALIZAR una compra editable. BORRADOR y PENDIENTE pueden reemplazar
     * partidas porque todavia no registran recepciones; los importes siempre se
     * recalculan en servidor para mantener cabecera, partidas y CxP consistentes.
     */
    @Transactional
    public CompraResponseDTO actualizar(Long id, CompraUpdateDTO dto) {
        log.info("Actualizando compra ID: {}", id);
        
        CompraModel compra = compraRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new ResourceNotFoundException("Compra no encontrada con id: " + id));
        String estadoOriginal = compra.getEstado();
        boolean esBorrador = "BORRADOR".equals(estadoOriginal);
        boolean esPendiente = "PENDIENTE".equals(estadoOriginal);
        boolean permiteEditarPartidas = esBorrador || esPendiente;
        
        if ("CANCELADA".equals(estadoOriginal)) {
            throw new ValidationException("No se puede actualizar una compra cancelada");
        }
        if ("RECIBIDA".equals(estadoOriginal) || "RECIBIDA_PARCIAL".equals(estadoOriginal)) {
            throw new ValidationException("No se puede actualizar una compra ya recibida");
        }
        if (dto.getEstado() != null && !estadoOriginal.equalsIgnoreCase(dto.getEstado().trim())) {
            throw new ValidationException("Las transiciones de estado deben realizarse con su acción específica");
        }
        if (dto.getDetalles() != null && !permiteEditarPartidas) {
            throw new ValidationException("Las partidas solo pueden editarse en una compra BORRADOR o PENDIENTE");
        }
        if (dto.getComprobanteId() != null && !dto.getComprobanteId().equals(compra.getComprobanteId())) {
            ComprobanteCompraModel comprobante = comprobanteCompraService.exigirDisponible(
                    dto.getComprobanteId(), obtenerUsuarioAutenticado());
            comprobanteCompraService.vincular(comprobante, compra);
        }
        
        // Actualizar campos
        if (dto.getFolio() != null) compra.setFolio(dto.getFolio());
        if (dto.getFechaCompra() != null) compra.setFechaCompra(dto.getFechaCompra());
        if (dto.getFechaRecepcion() != null) compra.setFechaRecepcion(dto.getFechaRecepcion());
        
        if (dto.getProveedorId() != null) {
            ProveedorModel proveedor = proveedorRepository.findById(dto.getProveedorId())
                    .orElseThrow(() -> new ResourceNotFoundException("Proveedor no encontrado"));
            if (!Boolean.TRUE.equals(proveedor.getActivo())) {
                throw new ValidationException("El proveedor está inactivo");
            }
            compra.setProveedor(proveedor);
            actualizarUltimoContactoProveedor(proveedor);
        }
        
        if (dto.getTipoDocumento() != null) compra.setTipoDocumento(dto.getTipoDocumento());
        if (dto.getNumeroDocumento() != null) compra.setNumeroDocumento(dto.getNumeroDocumento());
        if (dto.getMetodoPago() != null) compra.setMetodoPago(normalizarTexto(dto.getMetodoPago()));
        if (dto.getObservaciones() != null) compra.setObservaciones(dto.getObservaciones());
        if (dto.getEntregadoPor() != null) compra.setEntregadoPor(dto.getEntregadoPor().trim());
        if (dto.getActivo() != null) compra.setActivo(dto.getActivo());

        if (permiteEditarPartidas) {
            double impuesto = dto.getImpuesto() != null ? dto.getImpuesto() : nvl(compra.getImpuesto());
            validarImporteNoNegativoFinito(impuesto, "impuesto");
            double subtotal = dto.getDetalles() != null
                    ? detalleCompraService.reemplazarDetallesEditables(id, dto.getDetalles())
                    : detalleCompraService.recalcularSubtotalEditable(id);
            double totalSinRedondear = subtotal + impuesto;
            validarImporteNoNegativoFinito(totalSinRedondear, "total");
            compra.setSubtotal(subtotal);
            compra.setImpuesto(redondear(impuesto));
            compra.setTotal(redondear(totalSinRedondear));
        }
        
        CompraModel updated = compraRepository.save(compra);
        sincronizarCuentaPorPagar(updated);
        log.info("Compra actualizada: {}", updated.getId());
        
        return mapToResponseDTO(updated);
    }

    /**
     * RECIBIR una compra (actualizar stock de insumos)
     */
    @Transactional
    public CompraResponseDTO recibirCompra(Long id) {
        log.info("Recibiendo compra ID: {}", id);
        String recibidoPor = obtenerUsuarioAutenticado();
        String recepcionId = UUID.randomUUID().toString();
        
        CompraModel compra = compraRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new ResourceNotFoundException("Compra no encontrada con id: " + id));
        
        if ("RECIBIDA".equals(compra.getEstado())) {
            return mapToResponseDTO(compra);
        }

        if ("BORRADOR".equals(compra.getEstado())) {
            throw new ValidationException("Debe confirmar el borrador antes de recibir la compra");
        }
        
        if ("CANCELADA".equals(compra.getEstado())) {
            throw new ValidationException("No se puede recibir una compra cancelada");
        }
        
        // Obtener detalles
        List<DetalleCompraModel> detalles = detalleCompraRepository.findByCompraId(id).stream()
                .sorted(Comparator.comparing(detalle -> detalle.getInsumo().getId()))
                .toList();
        
        if (detalles.isEmpty()) {
            throw new ValidationException("La compra no tiene detalles");
        }
        
        // Actualizar stock de cada insumo
        for (DetalleCompraModel detalle : detalles) {
            InsumoModel insumo = insumoRepository.findByIdForUpdate(detalle.getInsumo().getId())
                    .orElseThrow(() -> new ResourceNotFoundException(
                            "Insumo no encontrado con id: " + detalle.getInsumo().getId()));
            if (detalle.getCantidad() == null || !Double.isFinite(detalle.getCantidad()) || detalle.getCantidad() <= 0
                    || detalle.getFactorConversion() == null || !Double.isFinite(detalle.getFactorConversion())
                    || detalle.getFactorConversion() <= 0
                    || (detalle.getCantidadRecibida() != null
                        && (!Double.isFinite(detalle.getCantidadRecibida()) || detalle.getCantidadRecibida() < 0
                            || detalle.getCantidadRecibida() > detalle.getCantidad()))) {
                throw new ValidationException("La partida de compra tiene cantidades o factor inválidos");
            }
            
            double cantidadRecibidaAnterior = detalle.getCantidadRecibida() != null ? detalle.getCantidadRecibida() : 0.0;
            double cantidadPendiente = Math.max((detalle.getCantidad() != null ? detalle.getCantidad() : 0.0) - cantidadRecibidaAnterior, 0.0);
            if (cantidadPendiente <= 0) {
                continue;
            }

            double cantidadEnUnidadConsumo = cantidadPendiente * detalle.getFactorConversion();
            double stockAnterior = insumo.getStockActual() != null ? insumo.getStockActual() : 0.0;
            
            double stockNuevo = stockAnterior + cantidadEnUnidadConsumo;
            if (!Double.isFinite(stockAnterior) || !Double.isFinite(stockNuevo)) {
                throw new ValidationException("El stock calculado para la recepción no es válido");
            }
            insumo.setStockActual(stockNuevo);
            insumo.invalidarRevisionSiCompraDifiere(detalle.getCostoPorUnidadConsumo());
            insumoRepository.save(insumo);
            
            log.info("Stock actualizado - Insumo: {}, Anterior: {}, Nuevo: {}, +{} {}", 
                    insumo.getNombre(), stockAnterior, stockNuevo, 
                    cantidadEnUnidadConsumo, insumo.getUnidadMedida().getSimbolo());
            
            // Aquí deberías registrar en Kardex
            kardexService.registrarEntradaCompra(
                    insumo.getId(),
                    cantidadEnUnidadConsumo,
                    detalle.getCostoPorUnidadConsumo(),
                    compra.getFolio(),
                    compra.getId(),
                    "Entrada por compra: " + compra.getFolio(),
                    stockAnterior,
                    stockNuevo,
                    null,
                    recibidoPor,
                    recepcionId
            );

            detalle.setCantidadRecibida(detalle.getCantidad());
            detalle.setMotivoNoRecepcion(null);
            detalleCompraRepository.save(detalle);
        }
        
        compra.setEstado("RECIBIDA");
        compra.setFechaRecepcion(LocalDate.now());
        
        CompraModel updated = compraRepository.save(compra);
        log.info("Compra recibida exitosamente");
        actualizarUltimoContactoProveedor(compra.getProveedor());

        return mapToResponseDTO(updated);
    }

    /**
     * CONFIRMAR un borrador sin recibir mercancia. La confirmacion habilita el
     * flujo normal de la compra y sincroniza la cuenta por pagar cuando aplique.
     */
    @Transactional
    public CompraResponseDTO confirmarBorrador(Long id) {
        CompraModel compra = compraRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new ResourceNotFoundException("Compra no encontrada con id: " + id));

        if (!"BORRADOR".equals(compra.getEstado())) {
            throw new ValidationException("Solo se puede confirmar una compra en estado BORRADOR");
        }
        if (!Boolean.TRUE.equals(compra.getActivo())) {
            throw new ValidationException("No se puede confirmar una compra inactiva");
        }
        if (compra.getComprobanteId() == null) {
            throw new ValidationException("Carga un comprobante antes de confirmar la compra");
        }
        String metodoPago = normalizarTexto(compra.getMetodoPago());
        if (metodoPago == null) {
            throw new ValidationException("Debe indicar el método de pago antes de confirmar");
        }

        double subtotalCalculado = detalleCompraService.calcularSubtotalValidoBorrador(id);
        if (subtotalCalculado <= 0) {
            throw new ValidationException("El borrador debe tener al menos un detalle válido");
        }
        double impuesto = nvl(compra.getImpuesto());
        validarImporteNoNegativoFinito(impuesto, "impuesto");
        double totalSinRedondear = subtotalCalculado + impuesto;
        validarImporteNoNegativoFinito(totalSinRedondear, "total");
        double totalCalculado = redondear(totalSinRedondear);
        if (totalCalculado <= 0
                || !importeCoincide(compra.getSubtotal(), subtotalCalculado)
                || !importeCoincide(compra.getTotal(), totalCalculado)) {
            throw new ValidationException("Los totales del borrador no coinciden con sus detalles; actualízalo antes de confirmar");
        }

        compra.setMetodoPago(metodoPago);
        compra.setEstado("PENDIENTE");
        CompraModel confirmada = compraRepository.save(compra);
        sincronizarCuentaPorPagar(confirmada);
        actualizarUltimoContactoProveedor(confirmada.getProveedor());
        return mapToResponseDTO(confirmada);
    }

    /**
     * CANCELAR una compra
     */
    @Transactional
    public CompraResponseDTO cancelarCompra(Long id, String motivo) {
        log.info("Cancelando compra ID: {}", id);
        
        CompraModel compra = compraRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new ResourceNotFoundException("Compra no encontrada con id: " + id));
        
        if ("RECIBIDA".equals(compra.getEstado()) || "RECIBIDA_PARCIAL".equals(compra.getEstado())) {
            throw new ValidationException("No se puede cancelar una compra ya recibida");
        }
        
        compra.setEstado("CANCELADA");
        compra.setObservaciones(compra.getObservaciones() + " | CANCELADA: " + motivo);
        
        CompraModel updated = compraRepository.save(compra);
        sincronizarCuentaPorPagar(updated);
        log.info("Compra cancelada");
        
        return mapToResponseDTO(updated);
    }

    /**
     * OBTENER compra por ID
     */
    @Transactional(readOnly = true)
    public CompraResponseDTO obtenerPorId(Long id) {
        CompraModel compra = compraRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Compra no encontrada con id: " + id));
        return mapToResponseDTO(compra);
    }

    /**
     * LISTAR todas las compras
     */
    @Transactional(readOnly = true)
    public List<CompraResponseDTO> listar() {
        return compraRepository.findByActivoTrue()
                .stream()
                .map(this::mapToResponseDTO)
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public Page<CompraResponseDTO> listarPaginado(
            String busqueda,
            String estado,
            String proveedor,
            LocalDate fechaInicio,
            LocalDate fechaFin,
            Pageable pageable) {
        return compraRepository.buscarPaginado(
                        normalizarTexto(busqueda),
                        normalizarTexto(estado),
                        normalizarTexto(proveedor),
                        fechaInicio,
                        fechaFin,
                        pageable)
                .map(this::mapToResponseDTO);
    }

    /**
     * LISTAR compras por proveedor
     */
    @Transactional(readOnly = true)
    public List<CompraResponseDTO> listarPorProveedor(Long proveedorId) {
        return compraRepository.findByProveedorIdAndActivoTrue(proveedorId)
                .stream()
                .map(this::mapToResponseDTO)
                .collect(Collectors.toList());
    }

    /**
     * LISTAR compras por estado
     */
    @Transactional(readOnly = true)
    public List<CompraResponseDTO> listarPorEstado(String estado) {
        return compraRepository.findByEstadoAndActivoTrue(estado)
                .stream()
                .map(this::mapToResponseDTO)
                .collect(Collectors.toList());
    }

    /**
     * LISTAR compras por rango de fechas
     */
    @Transactional(readOnly = true)
    public List<CompraResponseDTO> listarPorRangoFechas(LocalDate fechaInicio, LocalDate fechaFin) {
        return compraRepository.findByRangoFechas(fechaInicio, fechaFin)
                .stream()
                .map(this::mapToResponseDTO)
                .collect(Collectors.toList());
    }

    /**
     * BUSCAR compras por folio
     */
    @Transactional(readOnly = true)
    public List<CompraResponseDTO> buscarPorFolio(String folio) {
        return compraRepository.buscarPorFolio(folio)
                .stream()
                .map(this::mapToResponseDTO)
                .collect(Collectors.toList());
    }

    /**
     * ELIMINAR (desactivar) compra
     */
    @Transactional
    public void eliminar(Long id) {
        String usuario = obtenerUsuarioAutenticado();
        log.info("Eliminando (desactivando) compra ID: {} por usuario: {}", id, usuario);
        
        CompraModel compra = compraRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new ResourceNotFoundException("Compra no encontrada con id: " + id));
        
        if ("RECIBIDA".equals(compra.getEstado()) || "RECIBIDA_PARCIAL".equals(compra.getEstado())) {
            throw new ValidationException("No se puede eliminar una compra recibida");
        }
        
        compra.setActivo(false);
        compraRepository.save(compra);
        sincronizarCuentaPorPagar(compra);
        
        Long proveedorId = compra.getProveedor() != null ? compra.getProveedor().getId() : null;
        log.info(
                "Auditoria compra eliminada - id: {}, folio: {}, proveedorId: {}, estado: {}, usuario: {}",
                compra.getId(),
                compra.getFolio(),
                proveedorId,
                compra.getEstado(),
                usuario);
    }

    private String obtenerUsuarioAutenticado() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || authentication.getName() == null) {
            return "desconocido";
        }
        return authentication.getName();
    }

    private void actualizarUltimoContactoProveedor(ProveedorModel proveedor) {
        if (proveedor == null) {
            return;
        }

        proveedor.setFechaUltimoContacto(LocalDate.now());
        proveedorRepository.save(proveedor);
    }

    private void sincronizarCuentaPorPagar(CompraModel compra) {
        if (compra == null || compra.getId() == null) {
            return;
        }

        var cuentaExistente = cuentaPorPagarRepository.findByCompraId(compra.getId());
        boolean esCredito = "CREDITO".equalsIgnoreCase(normalizarTexto(compra.getMetodoPago()));
        boolean compraActiva = Boolean.TRUE.equals(compra.getActivo())
                && !"CANCELADA".equals(compra.getEstado())
                && !"BORRADOR".equals(compra.getEstado());
        double total = redondear(compra.getTotal() != null ? compra.getTotal() : 0.0);

        if (!esCredito || !compraActiva || total <= 0) {
            cuentaExistente.ifPresent(cuenta -> {
                if (nvl(cuenta.getMontoPagado()) > 0) {
                    cuenta.setEstado("CANCELADA");
                    cuenta.setActivo(false);
                } else {
                    cuenta.setMontoTotal(total);
                    cuenta.setSaldoPendiente(0.0);
                    cuenta.setEstado("CANCELADA");
                    cuenta.setActivo(false);
                }
                cuentaPorPagarRepository.save(cuenta);
            });
            return;
        }

        CuentaPorPagarModel cuenta = cuentaExistente.orElseGet(() -> CuentaPorPagarModel.builder()
                .compra(compra)
                .proveedor(compra.getProveedor())
                .fechaCuenta(compra.getFechaCompra() != null ? compra.getFechaCompra() : LocalDate.now())
                .montoPagado(0.0)
                .activo(true)
                .build());

        cuenta.setCompra(compra);
        cuenta.setProveedor(compra.getProveedor());
        cuenta.setFechaCuenta(compra.getFechaCompra() != null ? compra.getFechaCompra() : LocalDate.now());
        cuenta.setMontoTotal(total);
        cuenta.setSaldoPendiente(redondear(total - nvl(cuenta.getMontoPagado())));
        cuenta.setEstado(resolverEstadoCuenta(cuenta.getMontoTotal(), cuenta.getMontoPagado()));
        cuenta.setActivo(true);
        cuentaPorPagarRepository.save(cuenta);
    }

    private String resolverEstadoCuenta(Double montoTotal, Double montoPagado) {
        double total = nvl(montoTotal);
        double pagado = nvl(montoPagado);
        if (pagado <= 0) {
            return "PENDIENTE";
        }
        if (pagado >= total) {
            return "PAGADA";
        }
        return "PARCIAL";
    }

    private double nvl(Double valor) {
        return valor == null ? 0.0 : valor;
    }

    private double redondear(double valor) {
        return Math.round(valor * 100.0) / 100.0;
    }

    private void validarImporteNoNegativoFinito(double valor, String campo) {
        if (!Double.isFinite(valor) || valor < 0) {
            throw new ValidationException("El campo " + campo + " no puede ser negativo");
        }
    }

    private boolean importeCoincide(Double valor, double esperado) {
        return valor != null
                && Double.isFinite(valor)
                && Double.compare(redondear(valor), redondear(esperado)) == 0;
    }

    /**
     * Mapear de Entity a ResponseDTO
     */
   private CompraResponseDTO mapToResponseDTO(CompraModel compra) {
        ProveedorModel p = compra.getProveedor();
        
        // Construir nombre completo
        String nombreCompleto = p.getNombre() != null ? p.getNombre() : "";
        if (p.getApellidoPaterno() != null) {
            nombreCompleto += " " + p.getApellidoPaterno();
        }
        if (p.getApellidoMaterno() != null) {
            nombreCompleto += " " + p.getApellidoMaterno();
        }
        
        // 🔴 Obtener detalles directamente del repositorio
        List<DetalleCompraResponseDTO> detalles = detalleCompraRepository.findByCompraId(compra.getId())
                .stream()
                .map(d -> DetalleCompraResponseDTO.builder()
                        .id(d.getId())
                        .insumoId(d.getInsumo().getId())
                        .insumoNombre(d.getInsumo().getNombre())
                        .cantidad(d.getCantidad())
                        .factorConversion(d.getFactorConversion())
                        .cantidadRecibida(d.getCantidadRecibida())
                        .cantidadEnUnidadConsumo(d.getCantidadEnUnidadConsumo())
                        .cantidadPendiente(d.getCantidadPendiente())
                        .unidadCompraId(d.getUnidadCompra().getId())
                        .unidadCompraSimbolo(d.getUnidadCompra().getSimbolo())
                        .unidadConsumoId(d.getInsumo().getUnidadMedida().getId())
                        .unidadConsumoSimbolo(d.getInsumo().getUnidadMedida().getSimbolo())
                        .precioUnitario(d.getPrecioUnitario())
                        .costoPorUnidadConsumo(d.getCostoPorUnidadConsumo())
                        .subtotal(d.getSubtotal())
                        .observaciones(d.getObservaciones())
                        .motivoNoRecepcion(d.getMotivoNoRecepcion())
                        .build())
                .collect(Collectors.toList());
        
        return CompraResponseDTO.builder()
                .id(compra.getId())
                .folio(compra.getFolio())
                .fechaCompra(compra.getFechaCompra())
                .fechaRecepcion(compra.getFechaRecepcion())
                
                // Datos del proveedor
                .proveedorId(p.getId())
                .proveedorRazonSocial(p.getRazonSocial())
                .proveedorRfc(p.getRfc())
                .proveedorNombreCompleto(nombreCompleto.trim())
                .entregadoPor(compra.getEntregadoPor())
                .realizadoPor(compra.getRealizadoPor())
                .realizadoPorNombre(compraAutorNombreService.resolver(compra.getRealizadoPor()))
                .comprobanteId(compra.getComprobanteId())
                .comprobanteNombre(compra.getComprobanteNombre())
                
                .tipoDocumento(compra.getTipoDocumento())
                .numeroDocumento(compra.getNumeroDocumento())
                .metodoPago(compra.getMetodoPago())
                .subtotal(compra.getSubtotal())
                .impuesto(compra.getImpuesto())
                .total(compra.getTotal())
                .observaciones(compra.getObservaciones())
                .estado(compra.getEstado())
                .activo(compra.getActivo())
                .fechaRegistro(compra.getFechaRegistro())
                .fechaActualizacion(compra.getFechaActualizacion())
                .detalles(detalles)  // ✅ Ahora sí existe
                .build();
    }

    private String normalizarTexto(String valor) {
        if (valor == null) {
            return null;
        }
        String limpio = valor.trim();
        return limpio.isEmpty() ? null : limpio;
    }
}
