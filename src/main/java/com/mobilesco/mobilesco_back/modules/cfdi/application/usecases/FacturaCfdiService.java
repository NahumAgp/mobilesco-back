package com.mobilesco.mobilesco_back.modules.cfdi.application.usecases;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.mobilesco.mobilesco_back.modules.cfdi.domain.models.EstadosCfdi;
import com.mobilesco.mobilesco_back.modules.cfdi.domain.models.FacturaCfdiConceptoModel;
import com.mobilesco.mobilesco_back.modules.cfdi.domain.models.FacturaCfdiModel;
import com.mobilesco.mobilesco_back.modules.cfdi.infrastructure.in.api.dtos.CfdiDtos;
import com.mobilesco.mobilesco_back.modules.cfdi.infrastructure.out.persistence.repositories.FacturaCfdiConceptoRepository;
import com.mobilesco.mobilesco_back.modules.cfdi.infrastructure.out.persistence.repositories.FacturaCfdiEventoRepository;
import com.mobilesco.mobilesco_back.modules.cfdi.infrastructure.out.persistence.repositories.FacturaCfdiRepository;
import com.mobilesco.mobilesco_back.modules.compra.application.usecases.CompraDesdeFacturaCommand;
import com.mobilesco.mobilesco_back.modules.compra.application.usecases.CompraService;
import com.mobilesco.mobilesco_back.modules.compra.domain.models.CompraModel;
import com.mobilesco.mobilesco_back.modules.compra.domain.models.DetalleCompraModel;
import com.mobilesco.mobilesco_back.modules.compra.infrastructure.out.persistence.repositories.CompraRepository;
import com.mobilesco.mobilesco_back.modules.compra.infrastructure.out.persistence.repositories.DetalleCompraRepository;
import com.mobilesco.mobilesco_back.modules.insumo.domain.models.InsumoModel;
import com.mobilesco.mobilesco_back.modules.insumo.infrastructure.out.persistence.repositories.InsumoRepository;
import com.mobilesco.mobilesco_back.modules.proveedor.domain.models.ProveedorModel;
import com.mobilesco.mobilesco_back.modules.proveedor.infrastructure.out.persistence.repositories.ProveedorRepository;
import com.mobilesco.mobilesco_back.modules.shared.application.exceptions.ResourceNotFoundException;
import com.mobilesco.mobilesco_back.modules.shared.application.exceptions.ValidationException;
import com.mobilesco.mobilesco_back.modules.unidadmedida.domain.models.UnidadMedidaModel;
import com.mobilesco.mobilesco_back.modules.unidadmedida.infrastructure.out.persistence.repositories.UnidadMedidaRepository;

import lombok.RequiredArgsConstructor;

/**
 * Conciliación de facturas CFDI con el catálogo interno y su paso a compras. Ninguna operación de
 * este servicio mueve inventario: la entrada física se confirma en Almacén > Entradas.
 */
@Service
@RequiredArgsConstructor
public class FacturaCfdiService {

    private static final Set<String> ESTADOS_ORDEN_ABIERTA = Set.of("BORRADOR", "PENDIENTE", "RECIBIDA_PARCIAL");
    private static final Set<String> METODOS_PAGO = Set.of("EFECTIVO", "TRANSFERENCIA", "TARJETA", "CHEQUE", "CREDITO", "OTRO");
    private static final BigDecimal FACTOR_MAXIMO = new BigDecimal("1000000");
    private static final double TOLERANCIA = 0.000001;

    private final FacturaCfdiRepository facturaRepository;
    private final FacturaCfdiConceptoRepository conceptoRepository;
    private final FacturaCfdiEventoRepository eventoRepository;
    private final ProveedorRepository proveedorRepository;
    private final InsumoRepository insumoRepository;
    private final UnidadMedidaRepository unidadMedidaRepository;
    private final CompraRepository compraRepository;
    private final DetalleCompraRepository detalleCompraRepository;
    private final CompraService compraService;
    private final MotorEquivalenciasService motor;
    private final EquivalenciaService equivalenciaService;
    private final CfdiAuditoria auditoria;

    // ---------------------------------------------------------------- consultas

    @Transactional(readOnly = true)
    public Page<CfdiDtos.FacturaResumen> buscar(String busqueda, String estado, String estadoSat, Pageable pageable) {
        return facturaRepository.buscar(limpiar(busqueda), limpiar(estado), limpiar(estadoSat), pageable)
                .map(CfdiMapper::resumen);
    }

    @Transactional(readOnly = true)
    public CfdiDtos.FacturaDetalle obtener(Long id) {
        return detalle(facturaRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Factura no encontrada con id: " + id)));
    }

    @Transactional(readOnly = true)
    public FacturaCfdiModel obtenerXml(Long id) {
        FacturaCfdiModel factura = facturaRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Factura no encontrada con id: " + id));
        factura.getXmlContenido();
        return factura;
    }

    @Transactional(readOnly = true)
    public List<CfdiDtos.FacturaResumen> listarPorCompra(Long compraId) {
        return facturaRepository.findByCompraId(compraId).stream().map(CfdiMapper::resumen).toList();
    }

    // ---------------------------------------------------------------- conciliación

    @Transactional
    public CfdiDtos.FacturaDetalle asignarProveedor(Long id, Long proveedorId) {
        FacturaCfdiModel factura = bloquearEditable(id);
        ProveedorModel proveedor = proveedorRepository.findById(proveedorId)
                .orElseThrow(() -> new ResourceNotFoundException("Proveedor no encontrado con id: " + proveedorId));
        if (!Boolean.TRUE.equals(proveedor.getActivo())) {
            throw new ValidationException("El proveedor está inactivo");
        }
        if (proveedor.getRfc() != null && !proveedor.getRfc().isBlank()
                && !proveedor.getRfc().trim().equalsIgnoreCase(factura.getEmisorRfc())) {
            throw new ValidationException("El RFC del proveedor (" + proveedor.getRfc().trim()
                    + ") no coincide con el emisor de la factura (" + factura.getEmisorRfc() + ")");
        }
        boolean cambio = factura.getProveedor() != null && !factura.getProveedor().getId().equals(proveedor.getId());
        factura.setProveedor(proveedor);
        List<FacturaCfdiConceptoModel> conceptos = conceptoRepository.findByFacturaId(id);
        for (FacturaCfdiConceptoModel concepto : conceptos) {
            if (cambio) {
                // Las equivalencias son por proveedor: al cambiarlo se reinicia la conciliación.
                concepto.limpiarAsignacion();
                concepto.setEstadoConciliacion(EstadosCfdi.CONCEPTO_PENDIENTE);
            }
            motor.sugerir(concepto, proveedor.getId(), null);
        }
        factura.setEstado(FacturaCfdiImportacionService.estadoProceso(factura));
        auditoria.registrar(id, EstadosCfdi.EVENTO_PROVEEDOR, "Proveedor: " + CfdiMapper.nombreProveedor(proveedor)
                + (cambio ? " (se reinició la conciliación)" : ""));
        return detalle(factura);
    }

    /** Vuelve a calcular sugerencias de los conceptos sin resolver, opcionalmente contra una orden de compra. */
    @Transactional
    public CfdiDtos.FacturaDetalle sugerir(Long id, Long compraId) {
        FacturaCfdiModel factura = bloquearEditable(id);
        ProveedorModel proveedor = exigirProveedor(factura);
        List<DetalleCompraModel> detallesOrden = null;
        if (compraId != null) {
            CompraModel orden = compraDelProveedor(compraId, proveedor);
            detallesOrden = detalleCompraRepository.findByCompraId(orden.getId());
        }
        List<FacturaCfdiConceptoModel> conceptos = conceptoRepository.findByFacturaId(id);
        for (FacturaCfdiConceptoModel concepto : conceptos) {
            motor.sugerir(concepto, proveedor.getId(), detallesOrden);
        }
        factura.setEstado(FacturaCfdiImportacionService.estadoProceso(factura));
        auditoria.registrar(id, EstadosCfdi.EVENTO_SUGERENCIAS,
                compraId == null ? "Sugerencias contra el catálogo" : "Sugerencias contra la compra " + compraId);
        return detalle(factura);
    }

    @Transactional
    public CfdiDtos.Concepto conciliarConcepto(Long facturaId, Long conceptoId, CfdiDtos.ConciliarConceptoRequest req) {
        FacturaCfdiModel factura = bloquearEditable(facturaId);
        ProveedorModel proveedor = exigirProveedor(factura);
        FacturaCfdiConceptoModel concepto = conceptoRepository.findById(conceptoId)
                .filter(c -> c.getFactura().getId().equals(facturaId))
                .orElseThrow(() -> new ResourceNotFoundException("Concepto no encontrado en la factura"));
        String usuario = auditoria.usuarioActual();
        String accion = req.accion().trim().toUpperCase(Locale.ROOT);
        String detalleEvento;
        switch (accion) {
            case "CONFIRMAR" -> {
                InsumoModel insumo = insumoValido(req.insumoId());
                UnidadMedidaModel unidad = unidadValida(req.unidadCompraId());
                BigDecimal factor = factorValido(req.factorConversion());
                boolean mismaSugerencia = concepto.getInsumo() != null && concepto.getInsumo().getId().equals(insumo.getId());
                String origen = mismaSugerencia && concepto.getOrigenSugerencia() != null
                        ? concepto.getOrigenSugerencia() : EstadosCfdi.ORIGEN_MANUAL;
                concepto.limpiarAsignacion();
                concepto.setInsumo(insumo);
                concepto.setUnidadCompra(unidad);
                concepto.setFactorConversion(factor);
                concepto.setOrigenSugerencia(origen);
                concepto.setEstadoConciliacion(EstadosCfdi.CONCEPTO_CONFIRMADO);
                concepto.setConciliadoPor(usuario);
                concepto.setFechaConciliacion(LocalDateTime.now());
                detalleEvento = "Línea " + concepto.getNumeroLinea() + " → " + insumo.getCodigo() + " " + insumo.getNombre()
                        + " (" + factor.stripTrailingZeros().toPlainString() + " " + insumo.getUnidadMedida().getSimbolo()
                        + " por " + unidad.getSimbolo() + ")";
                if (!Boolean.FALSE.equals(req.guardarEquivalencia())) {
                    var equivalencia = equivalenciaService.registrar(proveedor, concepto, insumo, unidad, factor);
                    concepto.setEquivalencia(equivalencia);
                    auditoria.registrar(facturaId, EstadosCfdi.EVENTO_EQUIVALENCIA,
                            "Equivalencia #" + equivalencia.getId() + " para el código "
                                    + (concepto.getNoIdentificacion() == null ? "(sin NoIdentificacion)" : concepto.getNoIdentificacion()));
                }
            }
            case "IGNORAR" -> {
                concepto.limpiarAsignacion();
                concepto.setEstadoConciliacion(EstadosCfdi.CONCEPTO_IGNORADO);
                concepto.setConciliadoPor(usuario);
                concepto.setFechaConciliacion(LocalDateTime.now());
                detalleEvento = "Línea " + concepto.getNumeroLinea() + " marcada como no inventariable";
            }
            case "PENDIENTE" -> {
                concepto.limpiarAsignacion();
                concepto.setEstadoConciliacion(EstadosCfdi.CONCEPTO_PENDIENTE);
                detalleEvento = "Línea " + concepto.getNumeroLinea() + " regresó a pendiente";
            }
            default -> throw new ValidationException("Acción no válida: usa CONFIRMAR, IGNORAR o PENDIENTE");
        }
        conceptoRepository.save(concepto);
        factura.setEstado(FacturaCfdiImportacionService.estadoProceso(factura));
        facturaRepository.save(factura);
        auditoria.registrar(facturaId, EstadosCfdi.EVENTO_CONCEPTO, detalleEvento);
        return CfdiMapper.concepto(concepto);
    }

    // ---------------------------------------------------------------- compras

    /** Compra directa sin orden previa. Es idempotente: si ya se generó, devuelve la misma compra. */
    @Transactional
    public CfdiDtos.ResultadoCompra generarCompra(Long id, CfdiDtos.GenerarCompraRequest req) {
        FacturaCfdiModel factura = bloquear(id);
        if (factura.getCompra() != null) {
            return resultadoExistente(factura);
        }
        validarVigente(factura);
        ProveedorModel proveedor = exigirProveedor(factura);
        String metodoPago = req.metodoPago().trim().toUpperCase(Locale.ROOT);
        if (!METODOS_PAGO.contains(metodoPago)) {
            throw new ValidationException("Método de pago no válido");
        }
        List<FacturaCfdiConceptoModel> conceptos = conceptoRepository.findByFacturaId(id);
        List<FacturaCfdiConceptoModel> confirmados = exigirConciliados(conceptos);
        BigDecimal tipoCambio = tipoCambio(factura);

        Map<Long, List<FacturaCfdiConceptoModel>> porInsumo = agruparPorInsumo(confirmados);
        List<CompraDesdeFacturaCommand.Partida> partidas = new ArrayList<>();
        for (List<FacturaCfdiConceptoModel> grupo : porInsumo.values()) {
            partidas.add(partida(grupo, tipoCambio));
        }

        BigDecimal impuestos = BigDecimal.ZERO;
        for (FacturaCfdiConceptoModel c : confirmados) {
            impuestos = impuestos.add(nvl(c.getImpuestosTrasladados())).subtract(nvl(c.getImpuestosRetenidos()));
        }
        impuestos = impuestos.multiply(tipoCambio).max(BigDecimal.ZERO);

        CompraModel compra = compraService.registrarDesdeFactura(new CompraDesdeFacturaCommand(
                proveedor,
                folioCompra(factura),
                factura.getUuid(),
                factura.getFechaEmision().toLocalDate(),
                metodoPago,
                impuestos.setScale(2, RoundingMode.HALF_UP).doubleValue(),
                observaciones(factura, conceptos, req.observaciones()),
                partidas));

        Map<Long, DetalleCompraModel> detalles = compra.getDetalles().stream()
                .collect(Collectors.toMap(d -> d.getInsumo().getId(), Function.identity()));
        confirmados.forEach(c -> c.setDetalleCompra(detalles.get(c.getInsumo().getId())));
        conceptoRepository.saveAll(confirmados);
        factura.setCompra(compra);
        factura.setEstado(EstadosCfdi.FACTURA_COMPRA_GENERADA);
        facturaRepository.save(factura);
        auditoria.registrar(id, EstadosCfdi.EVENTO_COMPRA, "Compra directa " + compra.getFolio() + " (#" + compra.getId()
                + ") con " + partidas.size() + " partidas, pendiente de recepción en almacén");
        return new CfdiDtos.ResultadoCompra(id, CfdiMapper.compra(compra), partidas.size(), List.of());
    }

    /** Vincula la factura con una compra/orden existente del mismo proveedor y reporta diferencias. */
    @Transactional
    public CfdiDtos.ResultadoCompra vincularCompra(Long id, Long compraId) {
        FacturaCfdiModel factura = bloquear(id);
        if (factura.getCompra() != null) {
            if (factura.getCompra().getId().equals(compraId)) {
                return resultadoExistente(factura);
            }
            throw new ValidationException("La factura ya está vinculada con la compra " + factura.getCompra().getFolio());
        }
        validarVigente(factura);
        ProveedorModel proveedor = exigirProveedor(factura);
        CompraModel compra = compraRepository.findByIdForUpdate(compraId)
                .orElseThrow(() -> new ResourceNotFoundException("Compra no encontrada con id: " + compraId));
        validarCompraDelProveedor(compra, proveedor);

        List<FacturaCfdiConceptoModel> confirmados = exigirConciliados(conceptoRepository.findByFacturaId(id));
        Map<Long, DetalleCompraModel> detalles = detalleCompraRepository.findByCompraId(compraId).stream()
                .collect(Collectors.toMap(d -> d.getInsumo().getId(), Function.identity(), (a, b) -> a));
        List<String> faltantes = confirmados.stream()
                .filter(c -> !detalles.containsKey(c.getInsumo().getId()))
                .map(c -> "línea " + c.getNumeroLinea() + " (" + c.getInsumo().getNombre() + ")")
                .distinct()
                .toList();
        if (!faltantes.isEmpty()) {
            throw new ValidationException("La compra " + compra.getFolio() + " no incluye: " + String.join(", ", faltantes)
                    + ". Ajusta la compra o genera una compra directa.");
        }

        List<String> diferencias = new ArrayList<>();
        for (var entrada : agruparPorInsumo(confirmados).entrySet()) {
            DetalleCompraModel detalle = detalles.get(entrada.getKey());
            double facturado = entrada.getValue().stream()
                    .mapToDouble(c -> c.getCantidad().multiply(c.getFactorConversion()).doubleValue())
                    .sum();
            double ordenado = detalle.getCantidad() * detalle.getFactorConversion();
            if (Math.abs(facturado - ordenado) > TOLERANCIA) {
                String unidad = detalle.getInsumo().getUnidadMedida().getSimbolo();
                diferencias.add(detalle.getInsumo().getNombre() + ": facturado " + redondear(facturado) + " " + unidad
                        + ", en compra " + redondear(ordenado) + " " + unidad);
            }
            entrada.getValue().forEach(c -> c.setDetalleCompra(detalle));
        }
        conceptoRepository.saveAll(confirmados);
        factura.setCompra(compra);
        factura.setEstado(EstadosCfdi.FACTURA_VINCULADA_ORDEN);
        facturaRepository.save(factura);
        auditoria.registrar(id, EstadosCfdi.EVENTO_VINCULO, "Vinculada con la compra " + compra.getFolio()
                + (diferencias.isEmpty() ? " sin diferencias" : ". Diferencias: " + String.join("; ", diferencias)));
        return new CfdiDtos.ResultadoCompra(id, CfdiMapper.compra(compra), detalles.size(), diferencias);
    }

    // ---------------------------------------------------------------- estado fiscal

    /**
     * Registra el estado fiscal verificado ante el SAT. Una cancelación no borra compras ni
     * movimientos de inventario: deja la factura bloqueada y registra que requiere conciliación.
     */
    @Transactional
    public CfdiDtos.FacturaDetalle registrarEstadoSat(Long id, CfdiDtos.EstadoSatRequest req) {
        FacturaCfdiModel factura = bloquear(id);
        String estado = req.estado().trim().toUpperCase(Locale.ROOT);
        if (!Set.of(EstadosCfdi.SAT_VIGENTE, EstadosCfdi.SAT_CANCELADO).contains(estado)) {
            throw new ValidationException("Estado SAT no válido: usa VIGENTE o CANCELADO");
        }
        String anterior = factura.getEstadoSat();
        factura.setEstadoSat(estado);
        factura.setFechaEstadoSat(LocalDateTime.now());
        facturaRepository.save(factura);
        StringBuilder detalle = new StringBuilder(anterior + " → " + estado);
        if (req.motivo() != null && !req.motivo().isBlank()) {
            detalle.append(". ").append(req.motivo().trim());
        }
        if (EstadosCfdi.SAT_CANCELADO.equals(estado) && factura.getCompra() != null) {
            detalle.append(". La compra ").append(factura.getCompra().getFolio()).append(" (")
                    .append(factura.getCompra().getEstado())
                    .append(") requiere conciliación; las entradas de almacén no se modifican.");
        }
        auditoria.registrar(id, EstadosCfdi.EVENTO_ESTADO_SAT, detalle.toString());
        return detalle(factura);
    }

    // ---------------------------------------------------------------- apoyo

    private CfdiDtos.FacturaDetalle detalle(FacturaCfdiModel factura) {
        List<CompraModel> ordenes = factura.getProveedor() == null || factura.cerrada() ? List.of()
                : compraRepository.findByProveedorIdAndActivoTrue(factura.getProveedor().getId()).stream()
                        .filter(c -> ESTADOS_ORDEN_ABIERTA.contains(c.getEstado()))
                        .sorted(Comparator.comparing(CompraModel::getFechaCompra).reversed())
                        .limit(20)
                        .toList();
        return CfdiMapper.detalle(factura, conceptoRepository.findByFacturaId(factura.getId()),
                eventoRepository.findByFacturaIdOrderByFechaAscIdAsc(factura.getId()), ordenes);
    }

    private FacturaCfdiModel bloquear(Long id) {
        return facturaRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new ResourceNotFoundException("Factura no encontrada con id: " + id));
    }

    private FacturaCfdiModel bloquearEditable(Long id) {
        FacturaCfdiModel factura = bloquear(id);
        validarVigente(factura);
        if (factura.cerrada()) {
            throw new ValidationException("La factura ya está ligada a la compra "
                    + factura.getCompra().getFolio() + "; su conciliación no puede modificarse");
        }
        return factura;
    }

    private static void validarVigente(FacturaCfdiModel factura) {
        if (factura.canceladaAnteSat()) {
            throw new ValidationException("La factura está cancelada ante el SAT; no puede conciliarse ni generar compras");
        }
    }

    private static ProveedorModel exigirProveedor(FacturaCfdiModel factura) {
        if (factura.getProveedor() == null) {
            throw new ValidationException("Asigna un proveedor a la factura antes de conciliarla");
        }
        return factura.getProveedor();
    }

    private CompraModel compraDelProveedor(Long compraId, ProveedorModel proveedor) {
        CompraModel compra = compraRepository.findById(compraId)
                .orElseThrow(() -> new ResourceNotFoundException("Compra no encontrada con id: " + compraId));
        validarCompraDelProveedor(compra, proveedor);
        return compra;
    }

    private static void validarCompraDelProveedor(CompraModel compra, ProveedorModel proveedor) {
        if (!Boolean.TRUE.equals(compra.getActivo()) || "CANCELADA".equals(compra.getEstado())) {
            throw new ValidationException("La compra " + compra.getFolio() + " está cancelada o inactiva");
        }
        if (!compra.getProveedor().getId().equals(proveedor.getId())) {
            throw new ValidationException("La compra " + compra.getFolio() + " pertenece a otro proveedor");
        }
    }

    private static List<FacturaCfdiConceptoModel> exigirConciliados(List<FacturaCfdiConceptoModel> conceptos) {
        List<String> pendientes = conceptos.stream().filter(c -> !c.resuelto())
                .map(c -> String.valueOf(c.getNumeroLinea())).toList();
        if (!pendientes.isEmpty()) {
            throw new ValidationException("Concilia todas las líneas antes de continuar. Pendientes: " + String.join(", ", pendientes));
        }
        List<FacturaCfdiConceptoModel> confirmados = conceptos.stream()
                .filter(c -> EstadosCfdi.CONCEPTO_CONFIRMADO.equals(c.getEstadoConciliacion())).toList();
        if (confirmados.isEmpty()) {
            throw new ValidationException("La factura no tiene conceptos de inventario confirmados");
        }
        for (FacturaCfdiConceptoModel c : confirmados) {
            if (!Boolean.TRUE.equals(c.getInsumo().getActivo()) || c.getInsumo().isConjunto()) {
                throw new ValidationException("El insumo de la línea " + c.getNumeroLinea() + " ya no está activo");
            }
        }
        return confirmados;
    }

    private static Map<Long, List<FacturaCfdiConceptoModel>> agruparPorInsumo(List<FacturaCfdiConceptoModel> confirmados) {
        Map<Long, List<FacturaCfdiConceptoModel>> grupos = new LinkedHashMap<>();
        confirmados.forEach(c -> grupos.computeIfAbsent(c.getInsumo().getId(), k -> new ArrayList<>()).add(c));
        return grupos;
    }

    /**
     * Construye la partida de compra de un insumo. Si todas las líneas usan la misma presentación se
     * conserva; si no, se expresa en la unidad base del insumo (cantidad × factor) para no perder piezas.
     */
    static CompraDesdeFacturaCommand.Partida partida(List<FacturaCfdiConceptoModel> grupo, BigDecimal tipoCambio) {
        FacturaCfdiConceptoModel primero = grupo.get(0);
        InsumoModel insumo = primero.getInsumo();
        boolean mismaPresentacion = grupo.stream().allMatch(c ->
                c.getUnidadCompra().getId() == primero.getUnidadCompra().getId()
                        && c.getFactorConversion().compareTo(primero.getFactorConversion()) == 0);
        BigDecimal neto = grupo.stream().map(FacturaCfdiConceptoModel::importeNeto)
                .reduce(BigDecimal.ZERO, BigDecimal::add).multiply(tipoCambio);
        BigDecimal cantidad;
        UnidadMedidaModel unidad;
        BigDecimal factor;
        if (mismaPresentacion) {
            cantidad = grupo.stream().map(FacturaCfdiConceptoModel::getCantidad).reduce(BigDecimal.ZERO, BigDecimal::add);
            unidad = primero.getUnidadCompra();
            factor = primero.getFactorConversion();
        } else {
            cantidad = grupo.stream().map(c -> c.getCantidad().multiply(c.getFactorConversion()))
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            unidad = insumo.getUnidadMedida();
            factor = BigDecimal.ONE;
        }
        BigDecimal precio = neto.divide(cantidad, 6, RoundingMode.HALF_UP);
        String lineas = grupo.stream().map(c -> String.valueOf(c.getNumeroLinea())).collect(Collectors.joining(", "));
        String observaciones = "CFDI línea" + (grupo.size() > 1 ? "s " : " ") + lineas
                + (primero.getNoIdentificacion() == null ? "" : " · código proveedor " + primero.getNoIdentificacion());
        return new CompraDesdeFacturaCommand.Partida(
                insumo, unidad, cantidad.doubleValue(), factor.doubleValue(), precio.doubleValue(),
                neto.setScale(2, RoundingMode.HALF_UP).doubleValue(),
                observaciones.length() > 255 ? observaciones.substring(0, 255) : observaciones);
    }

    private static BigDecimal tipoCambio(FacturaCfdiModel factura) {
        if ("MXN".equalsIgnoreCase(factura.getMoneda())) return BigDecimal.ONE;
        if (factura.getTipoCambio() == null || factura.getTipoCambio().signum() <= 0) {
            throw new ValidationException("La factura en " + factura.getMoneda() + " no indica tipo de cambio");
        }
        return factura.getTipoCambio();
    }

    private static String folioCompra(FacturaCfdiModel factura) {
        String folio = ((factura.getSerie() == null ? "" : factura.getSerie()) + (factura.getFolio() == null ? "" : factura.getFolio())).trim();
        String base = "CFDI-" + (folio.isEmpty() ? factura.getUuid().substring(0, 8) : folio);
        return base.length() > 50 ? base.substring(0, 50) : base;
    }

    private static String observaciones(FacturaCfdiModel factura, List<FacturaCfdiConceptoModel> conceptos, String extra) {
        List<FacturaCfdiConceptoModel> ignorados = conceptos.stream()
                .filter(c -> EstadosCfdi.CONCEPTO_IGNORADO.equals(c.getEstadoConciliacion())).toList();
        StringBuilder texto = new StringBuilder("Generada desde CFDI ").append(factura.getUuid());
        if (!"MXN".equalsIgnoreCase(factura.getMoneda())) {
            texto.append(" (").append(factura.getMoneda()).append(" a TC ").append(factura.getTipoCambio().toPlainString()).append(")");
        }
        if (!ignorados.isEmpty()) {
            BigDecimal importe = ignorados.stream().map(FacturaCfdiConceptoModel::importeNeto).reduce(BigDecimal.ZERO, BigDecimal::add);
            texto.append(". Conceptos no inventariables omitidos: ").append(ignorados.size())
                    .append(" por ").append(importe.setScale(2, RoundingMode.HALF_UP).toPlainString());
        }
        if (extra != null && !extra.isBlank()) {
            texto.append(". ").append(extra.trim());
        }
        return texto.length() > 500 ? texto.substring(0, 500) : texto.toString();
    }

    private CfdiDtos.ResultadoCompra resultadoExistente(FacturaCfdiModel factura) {
        CompraModel compra = factura.getCompra();
        return new CfdiDtos.ResultadoCompra(factura.getId(), CfdiMapper.compra(compra),
                detalleCompraRepository.findByCompraId(compra.getId()).size(), List.of());
    }

    private InsumoModel insumoValido(Long insumoId) {
        if (insumoId == null) throw new ValidationException("Selecciona el insumo interno");
        InsumoModel insumo = insumoRepository.findById(insumoId)
                .orElseThrow(() -> new ResourceNotFoundException("Insumo no encontrado con id: " + insumoId));
        if (!Boolean.TRUE.equals(insumo.getActivo()) || insumo.isConjunto()) {
            throw new ValidationException("El insumo " + insumo.getNombre() + " no está activo para compras");
        }
        return insumo;
    }

    private UnidadMedidaModel unidadValida(Long unidadId) {
        if (unidadId == null) throw new ValidationException("Selecciona la unidad de compra");
        return unidadMedidaRepository.findById(unidadId)
                .orElseThrow(() -> new ResourceNotFoundException("Unidad de medida no encontrada con id: " + unidadId));
    }

    private static BigDecimal factorValido(BigDecimal factor) {
        if (factor == null || factor.signum() <= 0 || factor.compareTo(FACTOR_MAXIMO) > 0
                || factor.stripTrailingZeros().scale() > 6) {
            throw new ValidationException("El factor de conversión debe ser mayor a cero (máximo 6 decimales)");
        }
        return factor.setScale(6, RoundingMode.UNNECESSARY);
    }

    private static BigDecimal nvl(BigDecimal valor) {
        return valor == null ? BigDecimal.ZERO : valor;
    }

    private static String redondear(double valor) {
        return BigDecimal.valueOf(valor).setScale(3, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString();
    }

    private static String limpiar(String valor) {
        if (valor == null) return null;
        String limpio = valor.trim();
        return limpio.isEmpty() || "TODOS".equalsIgnoreCase(limpio) ? null : limpio;
    }
}
