package com.mobilesco.mobilesco_back.modules.ordenproduccion.application.usecases;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.Objects;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.mobilesco.mobilesco_back.modules.auth.infrastructure.out.persistence.repositories.UsuarioRepository;
import com.mobilesco.mobilesco_back.modules.ordenproduccion.domain.models.*;
import com.mobilesco.mobilesco_back.modules.ordenproduccion.infrastructure.in.api.dtos.TrabajoAreaDTO;
import com.mobilesco.mobilesco_back.modules.ordenproduccion.infrastructure.out.persistence.repositories.*;
import com.mobilesco.mobilesco_back.modules.shared.application.exceptions.*;
import com.mobilesco.mobilesco_back.modules.notificacion.application.usecases.NotificacionService;
import com.mobilesco.mobilesco_back.modules.notificacion.domain.models.TipoNotificacion;
import lombok.RequiredArgsConstructor;

@Service @RequiredArgsConstructor
public class TrabajoAreaService {
    private final UsuarioRepository usuarioRepository;
    private final OrdenProduccionRepository ordenRepository;
    private final OrdenProduccionOperacionRepository operacionRepository;
    private final OrdenProduccionAvanceOperacionRepository avanceRepository;
    private final NotificacionService notificacionService;

    public void notificarLiberacion(OrdenProduccionModel orden) {
        orden.getDetalles().stream().flatMap(d->d.getOperaciones().stream())
            .map(OrdenProduccionOperacionModel::getAreaTrabajo).filter(java.util.Objects::nonNull)
            .map(area->area.getId()).distinct().forEach(areaId->
                usuarioRepository.findActivosPorArea(areaId).forEach(usuario->
                    notificacionService.notificarUsuario(usuario,TipoNotificacion.ACCION_REQUERIDA,
                        "Nueva orden de producción "+orden.getFolio(),
                        "Hay trabajo nuevo para tu área en "+orden.getFolio(),
                        "PRODUCCION","ORDEN_PRODUCCION",orden.getId(),"/produccion/mi-area")));
    }

    @Transactional(readOnly=true)
    public List<TrabajoAreaDTO> listar(String email) {
        Long areaId=areaUsuario(email);
        return operacionRepository.findTrabajoActivoPorArea(areaId,
                Set.of(EstadoOrdenProduccion.LIBERADA,EstadoOrdenProduccion.EN_PROCESO))
                .stream().map(this::mapear).toList();
    }

    @Transactional
    public TrabajoAreaDTO registrar(Long ordenId,Long operacionId,TrabajoAreaDTO.AvanceSolicitud solicitud,String email) {
        Long areaId=areaUsuario(email);
        String solicitudId;
        try { solicitudId=UUID.fromString(solicitud.solicitudId()).toString(); }
        catch(Exception ex) { throw new ValidationException("Identificador de avance inválido"); }
        OrdenProduccionModel orden=ordenRepository.findByIdForUpdate(ordenId)
                .orElseThrow(()->new ResourceNotFoundException("Orden de producción no encontrada"));
        OrdenProduccionOperacionModel operacion=operacionRepository.findById(operacionId)
                .orElseThrow(()->new ResourceNotFoundException("Operación de producción no encontrada"));
        if(!operacion.getDetalle().getOrden().getId().equals(ordenId)
                || operacion.getAreaTrabajo()==null || !operacion.getAreaTrabajo().getId().equals(areaId))
            throw new ValidationException("La tarea no pertenece a tu área");
        var anterior=avanceRepository.findBySolicitudId(solicitudId);
        if(anterior.isPresent()) {
            var evento=anterior.get();
            if(!evento.getOperacionOrden().getId().equals(operacionId)
                    || evento.getCantidad().compareTo(solicitud.cantidad())!=0
                    || !evento.getUsuario().equals(email)
                    || !Objects.equals(evento.getObservaciones(),solicitud.observaciones()))
                throw new ValidationException("El identificador de avance ya se usó con otros datos");
            return mapear(operacion);
        }
        if(orden.getEstado()!=EstadoOrdenProduccion.LIBERADA && orden.getEstado()!=EstadoOrdenProduccion.EN_PROCESO)
            throw new ValidationException("La orden no acepta avances");
        if(operacion.getEstado()==EstadoOperacionProduccion.TERMINADA)
            throw new ValidationException("La operación ya terminó");
        BigDecimal disponible=disponible(operacion);
        if(solicitud.cantidad().compareTo(disponible)>0)
            throw new ValidationException("Solo hay "+disponible+" piezas disponibles del paso anterior");
        BigDecimal nuevo=operacion.getCantidadCompletada().add(solicitud.cantidad());
        if(nuevo.compareTo(operacion.getDetalle().getCantidadPlaneada())>0)
            throw new ValidationException("El avance supera la cantidad planeada");
        if(operacion.getFechaInicio()==null) operacion.setFechaInicio(LocalDateTime.now());
        operacion.setCantidadCompletada(nuevo);
        operacion.setEstado(nuevo.compareTo(operacion.getDetalle().getCantidadPlaneada())>=0
                ? EstadoOperacionProduccion.TERMINADA : EstadoOperacionProduccion.EN_PROCESO);
        if(operacion.getEstado()==EstadoOperacionProduccion.TERMINADA) operacion.setFechaFin(LocalDateTime.now());
        if(orden.getEstado()==EstadoOrdenProduccion.LIBERADA) orden.setEstado(EstadoOrdenProduccion.EN_PROCESO);
        orden.setActualizadoPor(email);
        avanceRepository.save(OrdenProduccionAvanceOperacionModel.builder()
                .operacionOrden(operacion).solicitudId(solicitudId).cantidad(solicitud.cantidad())
                .usuario(email).observaciones(solicitud.observaciones()).build());
        operacionRepository.save(operacion);
        ordenRepository.save(orden);
        return mapear(operacion);
    }

    private Long areaUsuario(String email) {
        var usuario=usuarioRepository.findByEmail(email)
                .orElseThrow(()->new ResourceNotFoundException("Usuario no encontrado"));
        if(usuario.getEmpleado()==null || usuario.getEmpleado().getAreaTrabajo()==null
                || !Boolean.TRUE.equals(usuario.getEmpleado().getAreaTrabajo().getActivo()))
            throw new ValidationException("Tu usuario necesita un empleado con área de trabajo activa");
        return usuario.getEmpleado().getAreaTrabajo().getId();
    }

    private BigDecimal completada(OrdenProduccionOperacionModel op) {
        if(op.getEstado()==EstadoOperacionProduccion.TERMINADA && op.getCantidadCompletada().signum()==0)
            return op.getDetalle().getCantidadPlaneada();
        return op.getCantidadCompletada();
    }

    private BigDecimal disponible(OrdenProduccionOperacionModel op) {
        var anteriores=op.getDetalle().getOperaciones().stream()
                .filter(x->x.getSecuencia()<op.getSecuencia()).toList();
        if(anteriores.isEmpty())
            return op.getDetalle().getCantidadPlaneada().subtract(completada(op)).max(BigDecimal.ZERO);
        int secuenciaAnterior=anteriores.stream().mapToInt(OrdenProduccionOperacionModel::getSecuencia).max().orElseThrow();
        BigDecimal recibido=anteriores.stream().filter(x->x.getSecuencia()==secuenciaAnterior)
                .map(this::completada).min(Comparator.naturalOrder()).orElse(BigDecimal.ZERO);
        return recibido.subtract(completada(op)).max(BigDecimal.ZERO);
    }

    private TrabajoAreaDTO mapear(OrdenProduccionOperacionModel op) {
        var detalle=op.getDetalle();
        var orden=detalle.getOrden();
        var materiales=detalle.getMateriales().stream()
                .map(item->new TrabajoAreaDTO.Material(item.getCodigoSnapshot(),item.getNombreSnapshot(),
                        item.getUnidadSnapshot(),item.getCantidadRequerida())).toList();
        return new TrabajoAreaDTO(op.getId(),orden.getId(),orden.getFolio(),
                orden.getPedidoVenta()==null?null:orden.getPedidoVenta().getFolio(),
                detalle.getId(),detalle.getSkuSnapshot(),detalle.getNombreSnapshot(),
                op.getAreaTrabajo().getId(),op.getAreaNombreSnapshot(),op.getCentroTrabajoSnapshot(),
                op.getNombreSnapshot(),op.getSecuencia(),op.getEstado().name(),
                detalle.getCantidadPlaneada(),completada(op),disponible(op),
                op.getRepeticionesPlaneadas(),op.getInstruccionesSnapshot(),op.getCortesSnapshot(),
                op.getDoblecesSnapshot(),op.getCalidadSnapshot(),orden.getFechaCompromiso(),materiales);
    }
}
