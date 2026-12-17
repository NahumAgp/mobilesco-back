package com.mobilesco.mobilesco_back.modules.ordenproduccion.application.usecases;

import com.mobilesco.mobilesco_back.modules.shared.domain.ColorEstructura;
import java.math.*;
import java.time.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.data.domain.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.mobilesco.mobilesco_back.dto.common.PageResponseDTO;
import com.mobilesco.mobilesco_back.modules.cliente.domain.models.ClienteModel;
import com.mobilesco.mobilesco_back.modules.cliente.infrastructure.out.persistence.repositories.ClienteRepository;
import com.mobilesco.mobilesco_back.modules.cotizacion.domain.models.*;
import com.mobilesco.mobilesco_back.modules.cotizacion.infrastructure.out.persistence.repositories.CotizacionRepository;
import com.mobilesco.mobilesco_back.modules.insumo.application.usecases.StockMinimoNotificacionService;
import com.mobilesco.mobilesco_back.modules.insumo.domain.models.InsumoModel;
import com.mobilesco.mobilesco_back.modules.insumo.infrastructure.out.persistence.repositories.InsumoRepository;
import com.mobilesco.mobilesco_back.modules.kardex.application.usecases.KardexService;
import com.mobilesco.mobilesco_back.modules.ordenproduccion.domain.models.*;
import com.mobilesco.mobilesco_back.modules.ordenproduccion.infrastructure.in.api.dtos.*;
import com.mobilesco.mobilesco_back.modules.ordenproduccion.infrastructure.in.api.dtos.OrdenProduccionAccionesDTO.*;
import com.mobilesco.mobilesco_back.modules.ordenproduccion.infrastructure.out.persistence.repositories.*;
import com.mobilesco.mobilesco_back.modules.producto.domain.models.*;
import com.mobilesco.mobilesco_back.modules.producto.infrastructure.out.persistence.repositories.*;
import com.mobilesco.mobilesco_back.modules.pedidoventa.domain.models.*;
import com.mobilesco.mobilesco_back.modules.pedidoventa.infrastructure.out.persistence.repositories.PedidoVentaRepository;
import com.mobilesco.mobilesco_back.modules.pedidoventa.application.usecases.AlertaFaltanteInsumosPedidoService;
import com.mobilesco.mobilesco_back.modules.productoterminado.application.usecases.InventarioProductoTerminadoService;
import com.mobilesco.mobilesco_back.modules.salidainsumo.domain.models.*;
import com.mobilesco.mobilesco_back.modules.salidainsumo.infrastructure.out.persistence.repositories.*;
import com.mobilesco.mobilesco_back.modules.shared.application.exceptions.*;
import lombok.RequiredArgsConstructor;

@Service @RequiredArgsConstructor
public class OrdenProduccionService {
    static final String COLOR_ESTRUCTURA_DEFAULT=ColorEstructura.PREDETERMINADO;
    private static final BigDecimal CIEN = new BigDecimal("100");
    private final OrdenProduccionRepository ordenRepository;
    private final OrdenProduccionOperacionRepository operacionOrdenRepository;
    private final OrdenProduccionAvanceRepository avanceRepository;
    private final ProductoRepository productoRepository;
    private final ProductoInsumoRepository productoInsumoRepository;
    private final ProductoOperacionRepository productoOperacionRepository;
    private final ClienteRepository clienteRepository;
    private final CotizacionRepository cotizacionRepository;
    private final PedidoVentaRepository pedidoVentaRepository;
    private final InsumoRepository insumoRepository;
    private final SalidaInsumoRepository salidaRepository;
    private final DetalleSalidaInsumoRepository detalleSalidaRepository;
    private final KardexService kardexService;
    private final StockMinimoNotificacionService stockMinimoNotificacionService;
    private final InventarioProductoTerminadoService inventarioProductoTerminadoService;
    private final AlertaFaltanteInsumosPedidoService alertaFaltantesPedidoService;
    private final TrabajoAreaService trabajoAreaService;

    @Transactional(readOnly=true)
    public PageResponseDTO<OrdenProduccionResponseDTO> listar(EstadoOrdenProduccion estado, OrigenOrdenProduccion origen,
            String busqueda, LocalDate desde, LocalDate hasta, Pageable pageable) {
        String texto=limpiar(busqueda);
        Page<OrdenProduccionResponseDTO> page=ordenRepository.buscar(estado, origen, texto, desde, hasta, pageable).map(this::mapear);
        return new PageResponseDTO<>(page.getContent(), page.getNumber(), page.getSize(), page.getTotalElements(), page.getTotalPages());
    }

    @Transactional(readOnly=true)
    public OrdenProduccionResponseDTO obtener(Long id){ return mapear(buscar(id)); }

    @Transactional(readOnly=true)
    public ProduccionPedido resumenPedido(Long pedidoId) {
        return ordenRepository.findFirstByPedidoVentaIdAndEstadoNotOrderByIdDesc(pedidoId,EstadoOrdenProduccion.CANCELADA)
                .map(o->new ProduccionPedido(o.getId(),porcentajeFabricacion(o))).orElse(null);
    }
    public record ProduccionPedido(Long ordenId, BigDecimal porcentajeFabricacion) {}

    @Transactional
    public void cancelarActivaDePedido(Long pedidoId,String usuario) {
        ordenRepository.findFirstByPedidoVentaIdAndEstadoNotOrderByIdDesc(pedidoId,EstadoOrdenProduccion.CANCELADA)
            .filter(o->o.getEstado()!=EstadoOrdenProduccion.TERMINADA)
            .ifPresent(o->{
                var motivo=new Cancelacion();
                motivo.setMotivo("Pedido de venta cancelado");
                cancelar(o.getId(),motivo,usuario);
            });
    }

    @Transactional
    public OrdenProduccionResponseDTO crear(OrdenProduccionRequestDTO dto, String usuario){
        validarFechas(dto.getFechaInicioProgramada(), dto.getFechaCompromiso());
        ClienteModel cliente=cliente(dto.getClienteId());
        OrdenProduccionModel orden=OrdenProduccionModel.builder().folio(folioTemporal())
            .origen(OrigenOrdenProduccion.MANUAL).estado(EstadoOrdenProduccion.BORRADOR).cliente(cliente)
            .fechaInicioProgramada(dto.getFechaInicioProgramada()).fechaCompromiso(dto.getFechaCompromiso())
            .observaciones(limpiar(dto.getObservaciones())).creadoPor(usuario).actualizadoPor(usuario).build();
        reemplazarPartidas(orden,dto.getPartidas());
        aplicarColorEstructura(orden,dto.getPartidas());
        ordenRepository.saveAndFlush(orden);
        orden.setFolio("OP-"+LocalDate.now().getYear()+"-"+String.format("%05d",orden.getId()));
        return mapear(ordenRepository.save(orden));
    }

    @Transactional
    public OrdenProduccionResponseDTO actualizar(Long id, OrdenProduccionRequestDTO dto, String usuario){
        OrdenProduccionModel orden=buscarParaActualizar(id);
        exigirBorrador(orden);
        validarFechas(dto.getFechaInicioProgramada(),dto.getFechaCompromiso());
        if(orden.getOrigen()==OrigenOrdenProduccion.MANUAL) orden.setCliente(cliente(dto.getClienteId()));
        orden.setFechaInicioProgramada(dto.getFechaInicioProgramada());
        orden.setFechaCompromiso(dto.getFechaCompromiso()); orden.setObservaciones(limpiar(dto.getObservaciones())); orden.setActualizadoPor(usuario);
        if(orden.getOrigen()==OrigenOrdenProduccion.MANUAL) sincronizarPartidas(orden,dto.getPartidas());
        aplicarColorEstructura(orden,dto.getPartidas());
        return mapear(ordenRepository.save(orden));
    }

    @Transactional
    public OrdenProduccionResponseDTO convertirCotizacion(Long cotizacionId, Conversion dto, String usuario){
        CotizacionModel cot=cotizacionRepository.findByIdForUpdate(cotizacionId).orElseThrow(()->new ResourceNotFoundException("Cotización no encontrada"));
        if(cot.getEstado()!=EstadoCotizacion.ACEPTADA) throw new ValidationException("Sólo una cotización aceptada puede convertirse en orden de producción");
        if(ordenRepository.existsByCotizacionId(cotizacionId)) throw new ValidationException("La cotización ya tiene una orden de producción");
        validarFechas(dto.getFechaInicioProgramada(),dto.getFechaCompromiso());
        OrdenProduccionModel orden=OrdenProduccionModel.builder().folio(folioTemporal()).origen(OrigenOrdenProduccion.COTIZACION)
            .estado(EstadoOrdenProduccion.BORRADOR).cotizacion(cot).cliente(cot.getCliente())
            .fechaInicioProgramada(dto.getFechaInicioProgramada()).fechaCompromiso(dto.getFechaCompromiso())
            .observaciones(limpiar(dto.getObservaciones())).creadoPor(usuario).actualizadoPor(usuario).build();
        for(CotizacionDetalleModel item:cot.getDetalles()) agregarPartida(orden,item.getProducto(),BigDecimal.valueOf(item.getCantidad()));
        ordenRepository.saveAndFlush(orden); orden.setFolio("OP-"+LocalDate.now().getYear()+"-"+String.format("%05d",orden.getId()));
        cot.setEstado(EstadoCotizacion.COMPLETADA); cotizacionRepository.save(cot);
        return mapear(ordenRepository.save(orden));
    }

    @Transactional
    public OrdenProduccionResponseDTO crearDesdePedido(Long pedidoId, Conversion dto, String usuario){
        PedidoVentaModel pedido=pedidoVentaRepository.findById(pedidoId).orElseThrow(()->new ResourceNotFoundException("Pedido de venta no encontrado"));
        if(pedido.getEstado()!=EstadoPedidoVenta.CONFIRMADO&&pedido.getEstado()!=EstadoPedidoVenta.EN_PRODUCCION&&pedido.getEstado()!=EstadoPedidoVenta.PARCIALMENTE_ENTREGADO)
            throw new ValidationException("El pedido debe estar confirmado antes de enviarse a producción");
        if(ordenRepository.existsByPedidoVentaIdAndEstadoNot(pedidoId,EstadoOrdenProduccion.CANCELADA))
            throw new ValidationException("El pedido ya tiene una orden de producción activa");
        validarFechas(dto.getFechaInicioProgramada(),dto.getFechaCompromiso());
        OrdenProduccionModel orden=OrdenProduccionModel.builder().folio(folioTemporal()).origen(OrigenOrdenProduccion.PEDIDO_VENTA)
            .estado(EstadoOrdenProduccion.BORRADOR).pedidoVenta(pedido).cliente(pedido.getCliente())
            .fechaInicioProgramada(dto.getFechaInicioProgramada()).fechaCompromiso(dto.getFechaCompromiso()!=null?dto.getFechaCompromiso():pedido.getFechaCompromiso())
            .observaciones(limpiar(dto.getObservaciones())).creadoPor(usuario).actualizadoPor(usuario).build();
        for(PedidoVentaDetalleModel item:pedido.getDetalles()){
            BigDecimal faltante=item.getCantidadSolicitada().subtract(item.getCantidadReservada()).subtract(item.getCantidadEntregada()).max(BigDecimal.ZERO);
            if(faltante.signum()>0) agregarPartida(orden,item.getProducto(),faltante,item);
        }
        if(orden.getDetalles().isEmpty()){
            pedido.setEstado(EstadoPedidoVenta.LISTO); pedido.setActualizadoPor(usuario); pedidoVentaRepository.save(pedido);
            throw new ValidationException("El pedido ya está cubierto con producto terminado disponible");
        }
        ordenRepository.saveAndFlush(orden); orden.setFolio("OP-"+LocalDate.now().getYear()+"-"+String.format("%05d",orden.getId()));
        pedido.setActualizadoPor(usuario); pedidoVentaRepository.save(pedido);
        alertaFaltantesPedidoService.notificarFaltantes(pedido.getId());
        trabajoAreaService.notificarPorLiberar(orden);
        return mapear(ordenRepository.save(orden));
    }

    @Transactional
    public OrdenProduccionResponseDTO liberar(Long id,String usuario){
        OrdenProduccionModel orden=buscarParaActualizar(id); exigirBorrador(orden);
        if(orden.getDetalles().isEmpty()) throw new ValidationException("La orden debe tener al menos un producto");
        Map<Long,OrdenProduccionInsumoModel> consolidados=new LinkedHashMap<>();
        orden.getInsumos().clear();
        for(OrdenProduccionDetalleModel detalle:orden.getDetalles()){
            ProductoModel producto=detalle.getProducto();
            if(!Boolean.TRUE.equals(producto.getActivo())) throw new ValidationException("El producto "+detalle.getSkuSnapshot()+" está inactivo");
            int unidades;
            try { unidades=detalle.getCantidadPlaneada().intValueExact(); } catch(ArithmeticException ex){ throw new ValidationException("La cantidad planeada de productos debe ser un número entero"); }
            List<ProductoInsumoModel> bom=productoInsumoRepository.findByProductoId(producto.getId());
            List<ProductoOperacionModel> ruta=productoOperacionRepository.findByProductoIdOrderByOrdenAsc(producto.getId()).stream().filter(p->Boolean.TRUE.equals(p.getActivo())).toList();
            if(bom.isEmpty()||bom.stream().anyMatch(x->x.getCantidad()==null||x.getCantidad()<=0)) throw new ValidationException("El producto "+producto.getSku()+" no tiene una BOM de insumos completa");
            if(ruta.isEmpty()||ruta.stream().anyMatch(x->x.getCantidad()==null||x.getCantidad()<=0)) throw new ValidationException("El producto "+producto.getSku()+" no tiene una ruta de operaciones completa");
            detalle.getMateriales().clear();
            for(var consumo:com.mobilesco.mobilesco_back.modules.producto.application.usecases.DespieceProducto.consolidar(bom)){
                InsumoModel ins=consumo.insumo();
                BigDecimal cantidad=consumo.cantidad().multiply(BigDecimal.valueOf(unidades)).setScale(4,RoundingMode.HALF_UP);
                detalle.getMateriales().add(OrdenProduccionMaterialPartidaModel.builder().detalle(detalle).insumoId(ins.getId())
                    .codigoSnapshot(ins.getCodigo()).nombreSnapshot(ins.getNombre())
                    .unidadSnapshot(ins.getUnidadMedida().getSimbolo()).cantidadRequerida(cantidad).build());
                consolidados.compute(ins.getId(),(key,actual)->{
                    if(actual==null) return OrdenProduccionInsumoModel.builder().orden(orden).insumo(ins).codigoSnapshot(ins.getCodigo())
                        .nombreSnapshot(ins.getNombre()).unidadSnapshot(ins.getUnidadMedida().getSimbolo()).cantidadRequerida(cantidad)
                        .cantidadSurtida(BigDecimal.ZERO).cantidadApartada(BigDecimal.ZERO).build();
                    actual.setCantidadRequerida(actual.getCantidadRequerida().add(cantidad)); return actual;
                });
            }
            detalle.getOperaciones().clear();
            for(ProductoOperacionModel po:ruta){
                int repeticiones=Math.multiplyExact(po.getCantidad(),unidades);
                var op=po.getOperacion();
                if(op.getCentroTrabajo()==null || !Boolean.TRUE.equals(op.getCentroTrabajo().getActivo())
                        || op.getCentroTrabajo().getAreaTrabajo()==null
                        || !Boolean.TRUE.equals(op.getCentroTrabajo().getAreaTrabajo().getActivo()))
                    throw new ValidationException("Asigna un área activa al centro de trabajo de "+op.getNombre()+" antes de liberar "+producto.getSku());
                detalle.getOperaciones().add(OrdenProduccionOperacionModel.builder().detalle(detalle).operacion(op)
                    .codigoSnapshot(op.getCodigo()).nombreSnapshot(op.getNombre()).centroTrabajoSnapshot(op.getCentroTrabajo().getNombre())
                    .areaTrabajo(op.getCentroTrabajo().getAreaTrabajo())
                    .areaNombreSnapshot(op.getCentroTrabajo().getAreaTrabajo().getNombre())
                    .instruccionesSnapshot(po.getInstruccionesTecnicas())
                    .cortesSnapshot(po.getIndicacionesCorte())
                    .doblecesSnapshot(po.getIndicacionesDoblez())
                    .calidadSnapshot(po.getCriteriosCalidad())
                    .secuencia(po.getOrden()).repeticionesPlaneadas(repeticiones)
                    .tiempoPlaneado(bd(po.getTiempoOperacionVigente()).multiply(BigDecimal.valueOf(repeticiones)).setScale(3,RoundingMode.HALF_UP))
                    .estado(EstadoOperacionProduccion.PENDIENTE).build());
            }
        }
        orden.getInsumos().addAll(consolidados.values());
        apartarDisponibles(orden);
        orden.setEstado(EstadoOrdenProduccion.LIBERADA); orden.setActualizadoPor(usuario);
        OrdenProduccionModel liberada=ordenRepository.save(orden);
        if(liberada.getPedidoVenta()!=null){
            liberada.getPedidoVenta().setEstado(EstadoPedidoVenta.EN_PRODUCCION);
            liberada.getPedidoVenta().setActualizadoPor(usuario);
            pedidoVentaRepository.save(liberada.getPedidoVenta());
        }
        trabajoAreaService.notificarLiberacion(liberada);
        return mapear(liberada);
    }

    private String folioTemporal() {
        return "TMP" + UUID.randomUUID().toString().replace("-", "").substring(0, 24);
    }

    @Transactional
    public OrdenProduccionResponseDTO surtir(Long id,Surtido dto,String usuario){
        String solicitudId;
        try { solicitudId=UUID.fromString(dto.getSolicitudId()).toString(); }
        catch (IllegalArgumentException | NullPointerException ex) { throw new ValidationException("El identificador del surtido no es válido"); }
        if(dto.getInsumos()==null||dto.getInsumos().isEmpty()) throw new ValidationException("El surtido necesita insumos");
        String solicitudHash=huellaSurtido(id,dto);
        OrdenProduccionModel orden=buscarParaActualizar(id);
        var previo=salidaRepository.findBySolicitudId(solicitudId);
        if(previo.isPresent()){
            SalidaInsumoModel salidaPrevia=previo.get();
            if(salidaPrevia.getOrdenProduccionModel()==null
                    || !Objects.equals(salidaPrevia.getOrdenProduccionModel().getId(),orden.getId())
                    || !solicitudHash.equals(salidaPrevia.getSolicitudHash()))
                throw new ValidationException("El identificador del surtido ya se usó con otros datos");
            return mapear(orden);
        }
        exigirActiva(orden);
        if(orden.getEstado()==EstadoOrdenProduccion.BORRADOR) throw new ValidationException("La orden debe estar liberada antes de surtir materiales");
        Set<Long> ids=new HashSet<>();
        for(Insumo item:dto.getInsumos()) if(!ids.add(item.getInsumoId())) throw new ValidationException("No repitas el mismo insumo en el surtido");
        Map<Long,OrdenProduccionInsumoModel> necesidades=orden.getInsumos().stream().collect(Collectors.toMap(x->x.getInsumo().getId(),Function.identity()));
        SalidaInsumoModel salida=SalidaInsumoModel.builder().solicitudId(solicitudId).solicitudHash(solicitudHash)
            .tipoSalida("PRODUCCION").ordenProduccion(orden.getFolio()).ordenProduccionModel(orden)
            .fechaSalida(LocalDateTime.now()).observaciones(limpiar(dto.getObservaciones())).cantidadTotal(0d).activo(true)
            .usuario(usuario).responsable(usuario).area("PRODUCCION").detalles(new ArrayList<>()).build();
        salidaRepository.saveAndFlush(salida); double total=0;
        for(Insumo item:dto.getInsumos()){
            OrdenProduccionInsumoModel necesidad=necesidades.get(item.getInsumoId());
            if(necesidad==null) throw new ValidationException("El insumo no pertenece a la orden");
            BigDecimal pendiente=necesidad.getCantidadRequerida().subtract(necesidad.getCantidadSurtida());
            if(item.getCantidad().compareTo(pendiente)>0) throw new ValidationException("La cantidad de "+necesidad.getNombreSnapshot()+" supera lo pendiente");
            InsumoModel ins=insumoRepository.findByIdForUpdate(item.getInsumoId()).orElseThrow(()->new ResourceNotFoundException("Insumo no encontrado"));
            double cantidad=item.getCantidad().doubleValue(), anterior=Optional.ofNullable(ins.getStockActual()).orElse(0d);
            BigDecimal apartadoGlobal=bd(ins.getStockApartado()), apartadoOrden=Optional.ofNullable(necesidad.getCantidadApartada()).orElse(BigDecimal.ZERO);
            BigDecimal apartadoOtras=apartadoGlobal.subtract(apartadoOrden).max(BigDecimal.ZERO);
            BigDecimal disponibleOrden=bd(anterior).subtract(apartadoOtras).max(BigDecimal.ZERO);
            if(disponibleOrden.add(new BigDecimal("0.0000001")).compareTo(item.getCantidad())<0)
                throw new ValidationException("Existencia disponible insuficiente para "+ins.getNombre()+". Disponible para esta orden: "+disponibleOrden+" "+ins.getUnidadMedida().getSimbolo());
            BigDecimal consumidoApartado=apartadoOrden.min(item.getCantidad());
            necesidad.setCantidadApartada(apartadoOrden.subtract(consumidoApartado).setScale(4,RoundingMode.HALF_UP));
            ins.setStockApartado(apartadoGlobal.subtract(consumidoApartado).max(BigDecimal.ZERO).doubleValue());
            double nuevo=anterior-cantidad; Double costo=Optional.ofNullable(kardexService.calcularCostoPromedio(ins.getId())).orElse(0d);
            ins.setStockActual(nuevo); insumoRepository.save(ins); stockMinimoNotificacionService.notificarSiCruzaMinimo(ins,anterior,nuevo);
            var detalle=DetalleSalidaInsumoModel.builder().salidaInsumo(salida).insumo(ins).cantidad(cantidad).stockAnterior(anterior).stockNuevo(nuevo)
                .costoUnitario(costo).costoTotal(cantidad*costo).observaciones(limpiar(dto.getObservaciones())).build();
            detalleSalidaRepository.save(detalle); salida.getDetalles().add(detalle);
            necesidad.setCantidadSurtida(necesidad.getCantidadSurtida().add(item.getCantidad()).setScale(4,RoundingMode.HALF_UP));
            kardexService.registrarSalidaProduccion(ins.getId(),cantidad,costo,orden.getId(),orden.getFolio(),dto.getObservaciones(),anterior,nuevo,salida.getId());
            total+=cantidad;
        }
        salida.setCantidadTotal(total); salidaRepository.save(salida); activar(orden,usuario);
        return mapear(ordenRepository.save(orden));
    }

    private String huellaSurtido(Long ordenId,Surtido dto){
        StringBuilder datos=new StringBuilder();
        agregarCampoHuella(datos,ordenId.toString());
        agregarCampoHuella(datos,limpiar(dto.getObservaciones()));
        agregarCampoHuella(datos,Integer.toString(dto.getInsumos().size()));
        if(dto.getInsumos().stream().anyMatch(item->item==null||item.getInsumoId()==null||item.getCantidad()==null||item.getCantidad().signum()<=0))
            throw new ValidationException("Cada insumo requiere identificador y cantidad positiva");
        dto.getInsumos().stream().sorted(Comparator.comparing(Insumo::getInsumoId)).forEach(item->{
            agregarCampoHuella(datos,item.getInsumoId().toString());
            agregarCampoHuella(datos,item.getCantidad().stripTrailingZeros().toPlainString());
        });
        try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(datos.toString().getBytes(StandardCharsets.UTF_8))); }
        catch (NoSuchAlgorithmException ex) { throw new IllegalStateException("SHA-256 no está disponible",ex); }
    }

    private void agregarCampoHuella(StringBuilder datos,String valor){
        if(valor==null) datos.append("-1:");
        else datos.append(valor.length()).append(':').append(valor);
    }

    @Transactional
    public OrdenProduccionResponseDTO cambiarOperacion(Long ordenId,Long operacionId,CambioOperacion dto,String usuario){
        OrdenProduccionModel orden=buscarParaActualizar(ordenId); exigirActiva(orden);
        if(orden.getEstado()==EstadoOrdenProduccion.BORRADOR) throw new ValidationException("La orden debe estar liberada");
        OrdenProduccionOperacionModel item=operacionOrdenRepository.findById(operacionId).orElseThrow(()->new ResourceNotFoundException("Operación de producción no encontrada"));
        if(!item.getDetalle().getOrden().getId().equals(ordenId)) throw new ValidationException("La operación no pertenece a la orden");
        if(item.getAreaTrabajo()!=null) throw new ValidationException("Registra las piezas de esta operación desde el tablero de su área");
        EstadoOperacionProduccion nuevo;
        try{ nuevo=EstadoOperacionProduccion.valueOf(dto.getEstado().toUpperCase(Locale.ROOT)); }catch(Exception ex){throw new ValidationException("Estado de operación inválido");}
        if(nuevo==EstadoOperacionProduccion.EN_PROCESO){
            if(item.getEstado()!=EstadoOperacionProduccion.PENDIENTE) throw new ValidationException("Sólo una operación pendiente puede iniciarse");
            boolean previasPendientes=item.getDetalle().getOperaciones().stream().anyMatch(x->x.getSecuencia()<item.getSecuencia()&&x.getEstado()!=EstadoOperacionProduccion.TERMINADA);
            if(previasPendientes) throw new ValidationException("Termina las operaciones anteriores antes de iniciar ésta");
            item.setFechaInicio(LocalDateTime.now()); activar(orden,usuario);
        } else if(nuevo==EstadoOperacionProduccion.TERMINADA){
            if(item.getEstado()!=EstadoOperacionProduccion.EN_PROCESO) throw new ValidationException("La operación debe estar en proceso antes de terminarse");
            item.setFechaFin(LocalDateTime.now());
        } else throw new ValidationException("No se puede regresar una operación a pendiente");
        item.setEstado(nuevo); operacionOrdenRepository.save(item); evaluarTerminacion(orden,usuario);
        return mapear(ordenRepository.save(orden));
    }

    @Transactional
    public OrdenProduccionResponseDTO registrarAvance(Long ordenId,Long partidaId,Avance dto,String usuario){
        OrdenProduccionModel orden=buscarParaActualizar(ordenId); exigirActiva(orden);
        if(orden.getEstado()==EstadoOrdenProduccion.BORRADOR) throw new ValidationException("La orden debe estar liberada");
        OrdenProduccionDetalleModel partida=orden.getDetalles().stream().filter(x->x.getId().equals(partidaId)).findFirst().orElseThrow(()->new ResourceNotFoundException("Partida no encontrada"));
        BigDecimal nuevo=partida.getCantidadTerminada().add(dto.getCantidad());
        if(nuevo.compareTo(partida.getCantidadPlaneada())>0) throw new ValidationException("El avance supera la cantidad planeada");
        if(partida.getOperaciones().isEmpty()) throw new ValidationException("La partida no tiene operaciones liberadas");
        int ultimaSecuencia=partida.getOperaciones().stream().mapToInt(OrdenProduccionOperacionModel::getSecuencia).max().orElseThrow();
        boolean salidaLista=partida.getOperaciones().stream().filter(x->x.getSecuencia()==ultimaSecuencia)
            .allMatch(x->(x.getEstado()==EstadoOperacionProduccion.TERMINADA && x.getCantidadCompletada().signum()==0
                    ? partida.getCantidadPlaneada() : x.getCantidadCompletada()).compareTo(nuevo)>=0);
        if(!salidaLista) throw new ValidationException("Primero registra el avance de la última operación para estas piezas");
        partida.setCantidadTerminada(nuevo); var avance=OrdenProduccionAvanceModel.builder().detalle(partida).cantidad(dto.getCantidad())
            .observaciones(limpiar(dto.getObservaciones())).usuario(usuario).build();
        partida.getAvances().add(avance); avanceRepository.saveAndFlush(avance);
        inventarioProductoTerminadoService.registrarEntradaProduccion(orden,partida,dto.getCantidad(),avance.getId(),usuario);
        actualizarPedidoVenta(orden,usuario); activar(orden,usuario); evaluarTerminacion(orden,usuario);
        return mapear(ordenRepository.save(orden));
    }

    @Transactional
    public OrdenProduccionResponseDTO cancelar(Long id,Cancelacion dto,String usuario){
        OrdenProduccionModel orden=buscarParaActualizar(id); exigirActiva(orden); liberarApartados(orden); orden.setEstado(EstadoOrdenProduccion.CANCELADA);
        PedidoVentaModel pedido=orden.getPedidoVenta();
        if(pedido!=null&&pedido.getEstado()!=EstadoPedidoVenta.ENTREGADO){
            boolean listo=pedido.getDetalles().stream().allMatch(d->d.getCantidadReservada().add(d.getCantidadEntregada()).compareTo(d.getCantidadSolicitada())>=0);
            pedido.setEstado(listo?EstadoPedidoVenta.LISTO:EstadoPedidoVenta.CONFIRMADO); pedido.setActualizadoPor(usuario); pedidoVentaRepository.save(pedido);
        }
        trabajoAreaService.notificarCancelacion(orden);
        orden.setMotivoCancelacion(dto.getMotivo().trim()); orden.setActualizadoPor(usuario); return mapear(ordenRepository.save(orden));
    }

    private void reemplazarPartidas(OrdenProduccionModel orden,List<OrdenProduccionRequestDTO.Partida> partidas){
        Set<Long> ids=new HashSet<>();
        for(var item:partidas){ if(!ids.add(item.getProductoId())) throw new ValidationException("No se puede repetir el mismo producto");
            ProductoModel p=productoRepository.findById(item.getProductoId()).orElseThrow(()->new ResourceNotFoundException("Producto no encontrado: "+item.getProductoId()));
            if(!Boolean.TRUE.equals(p.getActivo())) throw new ValidationException("El producto "+p.getSku()+" está inactivo"); agregarPartida(orden,p,item.getCantidad()); }
    }
    private void sincronizarPartidas(OrdenProduccionModel orden,List<OrdenProduccionRequestDTO.Partida> partidas){
        Map<Long,OrdenProduccionDetalleModel> existentes=orden.getDetalles().stream()
            .collect(Collectors.toMap(x->x.getProducto().getId(),Function.identity()));
        Set<Long> ids=new HashSet<>(); List<OrdenProduccionDetalleModel> nuevas=new ArrayList<>();
        for(var item:partidas){
            if(!ids.add(item.getProductoId())) throw new ValidationException("No se puede repetir el mismo producto");
            ProductoModel p=productoRepository.findById(item.getProductoId()).orElseThrow(()->new ResourceNotFoundException("Producto no encontrado: "+item.getProductoId()));
            if(!Boolean.TRUE.equals(p.getActivo())) throw new ValidationException("El producto "+p.getSku()+" está inactivo");
            if(item.getCantidad()==null||item.getCantidad().signum()<=0||item.getCantidad().stripTrailingZeros().scale()>0) throw new ValidationException("La cantidad planeada debe ser un número entero mayor a cero");
            OrdenProduccionDetalleModel detalle=existentes.get(item.getProductoId());
            if(detalle==null) detalle=OrdenProduccionDetalleModel.builder().orden(orden).producto(p).colorEstructura(COLOR_ESTRUCTURA_DEFAULT).cantidadTerminada(BigDecimal.ZERO.setScale(3)).build();
            detalle.setSkuSnapshot(p.getSku()); detalle.setNombreSnapshot(p.getNombre()); detalle.setCantidadPlaneada(item.getCantidad().setScale(3)); nuevas.add(detalle);
        }
        orden.getDetalles().clear(); orden.getDetalles().addAll(nuevas);
    }
    /** Color de estructura capturado por partida; si no se envía, se conserva el actual. */
    private void aplicarColorEstructura(OrdenProduccionModel orden,List<OrdenProduccionRequestDTO.Partida> partidas){
        if(partidas==null)return;
        Map<Long,String> colores=new HashMap<>();
        partidas.stream().filter(x->x.getProductoId()!=null&&x.getColorEstructura()!=null)
            .forEach(x->colores.put(x.getProductoId(),limpiar(x.getColorEstructura())));
        orden.getDetalles().forEach(d->{ Long productoId=d.getProducto().getId();
            if(!colores.containsKey(productoId)) return;
            String color=ColorEstructura.normalizar(colores.get(productoId));
            PedidoVentaDetalleModel venta=d.getPedidoVentaDetalle();
            if(venta!=null&&!color.equals(venta.getColorEstructura())){
                if(venta.getCantidadReservada().signum()>0||venta.getCantidadProducida().signum()>0||venta.getCantidadEntregada().signum()>0)
                    throw new ValidationException("El color de "+d.getSkuSnapshot()+" ya no puede cambiar: su venta tiene piezas listas o entregadas");
                venta.setColorEstructura(color);
            }
            d.setColorEstructura(color); });
    }
    private void agregarPartida(OrdenProduccionModel orden,ProductoModel p,BigDecimal cantidad){
        if(cantidad==null||cantidad.signum()<=0||cantidad.stripTrailingZeros().scale()>0) throw new ValidationException("La cantidad planeada debe ser un número entero mayor a cero");
        orden.getDetalles().add(OrdenProduccionDetalleModel.builder().orden(orden).producto(p).skuSnapshot(p.getSku()).nombreSnapshot(p.getNombre()).colorEstructura(COLOR_ESTRUCTURA_DEFAULT)
            .cantidadPlaneada(cantidad.setScale(3)).cantidadTerminada(BigDecimal.ZERO.setScale(3)).build());
    }
    private void agregarPartida(OrdenProduccionModel orden,ProductoModel p,BigDecimal cantidad,PedidoVentaDetalleModel pedidoDetalle){
        if(cantidad==null||cantidad.signum()<=0||cantidad.stripTrailingZeros().scale()>0) throw new ValidationException("La cantidad planeada debe ser un número entero mayor a cero");
        orden.getDetalles().add(OrdenProduccionDetalleModel.builder().orden(orden).producto(p).pedidoVentaDetalle(pedidoDetalle)
            .skuSnapshot(p.getSku()).nombreSnapshot(p.getNombre()).colorEstructura(ColorEstructura.normalizar(pedidoDetalle.getColorEstructura())).cantidadPlaneada(cantidad.setScale(3))
            .cantidadTerminada(BigDecimal.ZERO.setScale(3)).build());
    }
    private void actualizarPedidoVenta(OrdenProduccionModel orden,String usuario){
        PedidoVentaModel pedido=orden.getPedidoVenta(); if(pedido==null||pedido.getEstado()==EstadoPedidoVenta.ENTREGADO)return;
        boolean listo=pedido.getDetalles().stream().allMatch(d->d.getCantidadReservada().add(d.getCantidadEntregada()).compareTo(d.getCantidadSolicitada())>=0);
        if(listo&&pedido.getEstado()!=EstadoPedidoVenta.LISTO) trabajoAreaService.notificarPedidoListo(orden);
        pedido.setEstado(listo?EstadoPedidoVenta.LISTO:EstadoPedidoVenta.EN_PRODUCCION); pedido.setActualizadoPor(usuario); pedidoVentaRepository.save(pedido);
    }
    private ClienteModel cliente(Long id){ if(id==null)return null; ClienteModel c=clienteRepository.findById(id).orElseThrow(()->new ResourceNotFoundException("Cliente no encontrado")); if(!Boolean.TRUE.equals(c.getActivo()))throw new ValidationException("El cliente está inactivo"); return c; }
    private OrdenProduccionModel buscar(Long id){return ordenRepository.findById(id).orElseThrow(()->new ResourceNotFoundException("Orden de producción no encontrada"));}
    private OrdenProduccionModel buscarParaActualizar(Long id){return ordenRepository.findByIdForUpdate(id).orElseThrow(()->new ResourceNotFoundException("Orden de producción no encontrada"));}
    private void exigirBorrador(OrdenProduccionModel o){if(o.getEstado()!=EstadoOrdenProduccion.BORRADOR)throw new ValidationException("Sólo se puede modificar una orden en borrador");}
    private void exigirActiva(OrdenProduccionModel o){if(o.getEstado()==EstadoOrdenProduccion.CANCELADA||o.getEstado()==EstadoOrdenProduccion.TERMINADA)throw new ValidationException("La orden ya no admite cambios");}
    private void activar(OrdenProduccionModel o,String usuario){if(o.getEstado()==EstadoOrdenProduccion.LIBERADA)o.setEstado(EstadoOrdenProduccion.EN_PROCESO);o.setActualizadoPor(usuario);}
    private void evaluarTerminacion(OrdenProduccionModel o,String usuario){
        boolean cantidades=o.getDetalles().stream().allMatch(x->x.getCantidadTerminada().compareTo(x.getCantidadPlaneada())>=0);
        boolean operaciones=o.getDetalles().stream().flatMap(x->x.getOperaciones().stream()).allMatch(x->x.getEstado()==EstadoOperacionProduccion.TERMINADA);
        if(cantidades&&operaciones){liberarApartados(o);o.setEstado(EstadoOrdenProduccion.TERMINADA);o.setActualizadoPor(usuario);}
    }
    private void apartarDisponibles(OrdenProduccionModel orden){
        orden.getInsumos().stream().sorted(Comparator.comparing(x->x.getInsumo().getId())).forEach(necesidad->{
            InsumoModel insumo=insumoRepository.findByIdForUpdate(necesidad.getInsumo().getId())
                .orElseThrow(()->new ResourceNotFoundException("Insumo no encontrado"));
            BigDecimal existencia=bd(insumo.getStockActual()), apartadoGlobal=bd(insumo.getStockApartado());
            BigDecimal disponible=existencia.subtract(apartadoGlobal).max(BigDecimal.ZERO);
            BigDecimal pendiente=necesidad.getCantidadRequerida().subtract(necesidad.getCantidadSurtida());
            BigDecimal apartado=disponible.min(pendiente).setScale(4,RoundingMode.HALF_UP);
            necesidad.setInsumo(insumo); necesidad.setCantidadApartada(apartado);
            insumo.setStockApartado(apartadoGlobal.add(apartado).setScale(4,RoundingMode.HALF_UP).doubleValue());
            insumoRepository.save(insumo);
        });
    }
    private void liberarApartados(OrdenProduccionModel orden){
        orden.getInsumos().stream().filter(x->Optional.ofNullable(x.getCantidadApartada()).orElse(BigDecimal.ZERO).signum()>0)
            .sorted(Comparator.comparing(x->x.getInsumo().getId())).forEach(necesidad->{
                InsumoModel insumo=insumoRepository.findByIdForUpdate(necesidad.getInsumo().getId())
                    .orElseThrow(()->new ResourceNotFoundException("Insumo no encontrado"));
                BigDecimal apartado=necesidad.getCantidadApartada();
                insumo.setStockApartado(bd(insumo.getStockApartado()).subtract(apartado).max(BigDecimal.ZERO).doubleValue());
                necesidad.setCantidadApartada(BigDecimal.ZERO.setScale(4)); insumoRepository.save(insumo);
            });
    }
    private void validarFechas(LocalDate inicio,LocalDate compromiso){if(inicio!=null&&compromiso!=null&&compromiso.isBefore(inicio))throw new ValidationException("La fecha compromiso no puede ser anterior al inicio programado");}
    private BigDecimal bd(Double v){return BigDecimal.valueOf(v==null?0:v);}
    private String limpiar(String s){return s==null||s.isBlank()?null:s.trim();}
    private String nombreCliente(ClienteModel c){if(c==null)return null;if(c.getNombreComercial()!=null&&!c.getNombreComercial().isBlank())return c.getNombreComercial();if(c.getRazonSocial()!=null&&!c.getRazonSocial().isBlank())return c.getRazonSocial();return c.getNombre();}
    private OrdenProduccionResponseDTO mapear(OrdenProduccionModel o){
        var partidas=o.getDetalles().stream().map(d->OrdenProduccionResponseDTO.Partida.builder().id(d.getId()).productoId(d.getProducto().getId()).pedidoVentaDetalleId(d.getPedidoVentaDetalle()==null?null:d.getPedidoVentaDetalle().getId()).sku(d.getSkuSnapshot()).nombre(d.getNombreSnapshot())
            .cantidadPlaneada(d.getCantidadPlaneada()).cantidadTerminada(d.getCantidadTerminada()).porcentajeAvance(porcentaje(d.getCantidadTerminada(),d.getCantidadPlaneada())).colorEstructura(d.getColorEstructura()).build()).toList();
        var insumos=o.getInsumos().stream().map(i->{BigDecimal existencia=bd(i.getInsumo().getStockActual()),pendiente=i.getCantidadRequerida().subtract(i.getCantidadSurtida());
            BigDecimal apartado=Optional.ofNullable(i.getCantidadApartada()).orElse(BigDecimal.ZERO), apartadoGlobal=bd(i.getInsumo().getStockApartado());
            BigDecimal disponibleGeneral=existencia.subtract(apartadoGlobal).max(BigDecimal.ZERO), disponibleOrden=disponibleGeneral.add(apartado).min(existencia);
            return OrdenProduccionResponseDTO.Insumo.builder()
            .id(i.getId()).insumoId(i.getInsumo().getId()).codigo(i.getCodigoSnapshot()).nombre(i.getNombreSnapshot()).unidad(i.getUnidadSnapshot()).requerido(i.getCantidadRequerida()).surtido(i.getCantidadSurtida())
            .pendiente(pendiente).apartado(apartado).porApartar(pendiente.subtract(apartado).max(BigDecimal.ZERO)).existencia(existencia)
            .disponibleGeneral(disponibleGeneral).disponibleParaOrden(disponibleOrden).faltante(apartado.compareTo(pendiente)<0).build();}).toList();
        var ops=o.getDetalles().stream().flatMap(d->d.getOperaciones().stream().map(x->OrdenProduccionResponseDTO.Operacion.builder().id(x.getId()).partidaId(d.getId()).producto(d.getNombreSnapshot())
            .operacionId(x.getOperacion().getId()).codigo(x.getCodigoSnapshot()).nombre(x.getNombreSnapshot()).centroTrabajo(x.getCentroTrabajoSnapshot())
            .areaTrabajoId(x.getAreaTrabajo()==null?null:x.getAreaTrabajo().getId()).areaTrabajoNombre(x.getAreaNombreSnapshot())
            .instruccionesTecnicas(x.getInstruccionesSnapshot()).indicacionesCorte(x.getCortesSnapshot())
            .indicacionesDoblez(x.getDoblecesSnapshot()).criteriosCalidad(x.getCalidadSnapshot())
            .cantidadCompletada(x.getCantidadCompletada()).secuencia(x.getSecuencia())
            .repeticionesPlaneadas(x.getRepeticionesPlaneadas()).tiempoPlaneado(x.getTiempoPlaneado()).estado(x.getEstado().name()).fechaInicio(x.getFechaInicio()).fechaFin(x.getFechaFin()).build())).toList();
        var avances=o.getDetalles().stream().flatMap(d->d.getAvances().stream().map(a->OrdenProduccionResponseDTO.Avance.builder().id(a.getId()).partidaId(d.getId()).producto(d.getNombreSnapshot())
            .cantidad(a.getCantidad()).observaciones(a.getObservaciones()).usuario(a.getUsuario()).fechaRegistro(a.getFechaRegistro()).build())).sorted(Comparator.comparing(OrdenProduccionResponseDTO.Avance::getFechaRegistro).reversed()).toList();
        BigDecimal planeado=o.getDetalles().stream().map(OrdenProduccionDetalleModel::getCantidadPlaneada).reduce(BigDecimal.ZERO,BigDecimal::add), terminado=o.getDetalles().stream().map(OrdenProduccionDetalleModel::getCantidadTerminada).reduce(BigDecimal.ZERO,BigDecimal::add);
        return OrdenProduccionResponseDTO.builder().id(o.getId()).folio(o.getFolio()).origen(o.getOrigen().name()).estado(o.getEstado().name()).cotizacionId(o.getCotizacion()==null?null:o.getCotizacion().getId())
            .cotizacionFolio(o.getCotizacion()==null?null:o.getCotizacion().getFolio()).clienteId(o.getCliente()==null?null:o.getCliente().getId()).clienteNombre(nombreCliente(o.getCliente()))
            .pedidoVentaId(o.getPedidoVenta()==null?null:o.getPedidoVenta().getId()).pedidoVentaFolio(o.getPedidoVenta()==null?null:o.getPedidoVenta().getFolio())
            .fechaInicioProgramada(o.getFechaInicioProgramada()).fechaCompromiso(o.getFechaCompromiso()).observaciones(o.getObservaciones()).motivoCancelacion(o.getMotivoCancelacion())
            .creadoPor(o.getCreadoPor()).actualizadoPor(o.getActualizadoPor()).fechaRegistro(o.getFechaRegistro()).fechaActualizacion(o.getFechaActualizacion()).porcentajeAvance(porcentaje(terminado,planeado))
            .porcentajeFabricacion(porcentajeFabricacion(o))
            .tieneFaltantes(insumos.stream().anyMatch(OrdenProduccionResponseDTO.Insumo::isFaltante)).partidas(partidas).insumos(insumos).operaciones(ops).avances(avances).build();
    }
    private BigDecimal porcentaje(BigDecimal valor,BigDecimal total){return total==null||total.signum()==0?BigDecimal.ZERO:valor.multiply(CIEN).divide(total,2,RoundingMode.HALF_UP);}
    private BigDecimal porcentajeFabricacion(OrdenProduccionModel orden){
        BigDecimal total=BigDecimal.ZERO, completado=BigDecimal.ZERO;
        for(var partida:orden.getDetalles()) for(var operacion:partida.getOperaciones()){
            BigDecimal peso=operacion.getTiempoPlaneado().max(BigDecimal.ONE);
            BigDecimal cantidad=operacion.getEstado()==EstadoOperacionProduccion.TERMINADA
                    && operacion.getCantidadCompletada().signum()==0
                    ? partida.getCantidadPlaneada() : operacion.getCantidadCompletada();
            total=total.add(peso);
            completado=completado.add(peso.multiply(cantidad).divide(partida.getCantidadPlaneada(),6,RoundingMode.HALF_UP));
        }
        return porcentaje(completado,total).min(CIEN);
    }
}
