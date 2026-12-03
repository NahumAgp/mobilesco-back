package com.mobilesco.mobilesco_back.modules.ordenproduccion.application.usecases;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.Objects;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.mobilesco.mobilesco_back.modules.areatrabajo.domain.models.AreaTrabajoModel;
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
    private static final String RUTA_AVANCES="/ordenes-produccion/avances";
    private static final ZoneId PLANTA=ZoneId.of("America/Mexico_City");
    private static final Set<String> SUPERVISION=Set.of("SUPERVISOR_PRODUCCION","ADMIN","DIRECTOR_GENERAL","SUBDIRECCION_ADMINISTRATIVA");
    private final UsuarioRepository usuarioRepository;
    private final OrdenProduccionRepository ordenRepository;
    private final OrdenProduccionOperacionRepository operacionRepository;
    private final OrdenProduccionAvanceOperacionRepository avanceRepository;
    private final NotificacionService notificacionService;

    public void notificarPorLiberar(OrdenProduccionModel orden) {
        notificarRoles(SUPERVISION,TipoNotificacion.ACCION_REQUERIDA,"Orden por liberar "+orden.getFolio(),
                "Revisa "+orden.getFolio()+" y libérala para que las áreas empiecen a trabajar.",orden,"/ordenes-produccion/"+orden.getId());
    }

    public void notificarLiberacion(OrdenProduccionModel orden) {
        notificarAreas(orden,TipoNotificacion.ACCION_REQUERIDA,"Nueva orden de producción "+orden.getFolio(),
                "Hay trabajo nuevo para tu área en "+orden.getFolio());
        notificarRoles(Set.of("JEFE_ALMACEN"),TipoNotificacion.ACCION_REQUERIDA,"Material por surtir "+orden.getFolio(),
                "Surte los insumos de "+orden.getFolio()+".",orden,"/ordenes-produccion/"+orden.getId());
    }

    public void notificarCancelacion(OrdenProduccionModel orden) {
        notificarAreas(orden,TipoNotificacion.ALERTA,"Orden cancelada "+orden.getFolio(),
                "Detén el trabajo de "+orden.getFolio()+": la orden se canceló.");
    }

    public void notificarPedidoListo(OrdenProduccionModel orden) {
        String folio=orden.getPedidoVenta().getFolio();
        notificarRoles(Set.of("JEFE_LOGISTICA","ASISTENTE_GERENCIAL","DIRECTOR_GENERAL","SUBDIRECCION_ADMINISTRATIVA"),
                TipoNotificacion.EXITO,"Pedido listo "+folio,"El pedido "+folio+" está completo y listo para entregarse.",
                orden,"/ventas/"+orden.getPedidoVenta().getId());
    }

    private void notificarAreas(OrdenProduccionModel orden,TipoNotificacion tipo,String titulo,String mensaje) {
        orden.getDetalles().stream().flatMap(d->d.getOperaciones().stream())
            .map(OrdenProduccionOperacionModel::getAreaTrabajo).filter(Objects::nonNull)
            .map(area->area.getId()).distinct().forEach(areaId->notificarArea(areaId,orden,tipo,titulo,mensaje));
    }

    private void notificarArea(Long areaId,OrdenProduccionModel orden,TipoNotificacion tipo,String titulo,String mensaje) {
        usuarioRepository.findActivosPorArea(areaId).forEach(usuario->
            notificacionService.notificarUsuarioSiNoExiste(usuario,tipo,titulo,mensaje,
                "PRODUCCION","ORDEN_PRODUCCION",orden.getId(),RUTA_AVANCES));
    }

    private void notificarRoles(Set<String> roles,TipoNotificacion tipo,String titulo,String mensaje,
            OrdenProduccionModel orden,String ruta) {
        notificacionService.notificarRolesSiNoExiste(roles,tipo,titulo,mensaje,
                "PRODUCCION","ORDEN_PRODUCCION",orden.getId(),ruta);
    }

    /** Avisa a quien sigue: la siguiente área o, en el último paso, quien registra el producto terminado. */
    private void notificarSiguiente(OrdenProduccionModel orden,OrdenProduccionOperacionModel op) {
        var detalle=op.getDetalle();
        var siguiente=detalle.getOperaciones().stream().mapToInt(OrdenProduccionOperacionModel::getSecuencia)
                .filter(secuencia->secuencia>op.getSecuencia()).min();
        if(siguiente.isPresent()) {
            detalle.getOperaciones().stream().filter(x->x.getSecuencia()==siguiente.getAsInt())
                .filter(x->x.getAreaTrabajo()!=null && !x.getAreaTrabajo().getId().equals(op.getAreaTrabajo().getId()))
                .filter(x->disponible(x).signum()>0)
                .forEach(x->notificarArea(x.getAreaTrabajo().getId(),orden,TipoNotificacion.ACCION_REQUERIDA,
                    "Piezas listas para "+x.getNombreSnapshot()+" "+orden.getFolio(),
                    "Ya puedes trabajar "+detalle.getNombreSnapshot()+" en "+orden.getFolio()+"."));
            return;
        }
        BigDecimal salida=detalle.getOperaciones().stream().filter(x->x.getSecuencia().equals(op.getSecuencia()))
                .map(this::completada).min(Comparator.naturalOrder()).orElse(BigDecimal.ZERO);
        if(salida.compareTo(detalle.getCantidadTerminada())>0)
            notificarRoles(SUPERVISION,TipoNotificacion.ACCION_REQUERIDA,"Producto terminado por registrar "+orden.getFolio(),
                "Las áreas terminaron piezas de "+detalle.getNombreSnapshot()+". Regístralas como producto terminado.",
                orden,"/ordenes-produccion/"+orden.getId());
    }

    /** Con {@code todas} se consulta la planta completa; si no, los productos con trabajo del área, con su ruta completa. */
    @Transactional(readOnly=true)
    public List<TrabajoAreaDTO> listar(String email,boolean todas) {
        Long areaId=todas?null:areaUsuario(email).getId();
        return operacionRepository.findTrabajoActivo(areaId,
                Set.of(EstadoOrdenProduccion.LIBERADA,EstadoOrdenProduccion.EN_PROCESO))
                .stream().map(operacion->mapear(operacion,areaId)).toList();
    }

    @Transactional(readOnly=true)
    public TrabajoAreaDTO.Resumen resumen(String email,boolean todas) {
        AreaTrabajoModel area=todas?null:areaUsuario(email);
        Long areaId=area==null?null:area.getId();
        LocalDate hoy=LocalDate.now(PLANTA);
        var recientes=avanceRepository.findRecientes(areaId,PageRequest.of(0,10)).stream().map(a->{
            var op=a.getOperacionOrden();
            return new TrabajoAreaDTO.Avance(a.getId(),op.getDetalle().getOrden().getFolio(),op.getDetalle().getNombreSnapshot(),
                op.getNombreSnapshot(),op.getAreaNombreSnapshot(),a.getCantidad(),a.getUsuario(),a.getObservaciones(),a.getFechaRegistro().atZone(ZoneId.systemDefault()).toInstant());
        }).toList();
        return new TrabajoAreaDTO.Resumen(area==null?null:area.getNombre(),
                avanceRepository.sumarDesde(areaId,inicioDelDia(hoy)),
                avanceRepository.sumarDesde(areaId,inicioDelDia(hoy.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)))),
                recientes);
    }

    /**
     * Registra varias operaciones a la vez, en el orden de la ruta: lo capturado en un paso
     * cuenta como recibido para el siguiente. Si una cantidad no procede, no se guarda ninguna.
     */
    @Transactional
    public List<TrabajoAreaDTO> registrar(TrabajoAreaDTO.Registro solicitud,String email,boolean todas) {
        Long areaId=todas?null:areaUsuario(email).getId();
        UUID solicitudId;
        try { solicitudId=UUID.fromString(solicitud.solicitudId()); }
        catch(IllegalArgumentException ex) { throw new ValidationException("Identificador de avance inválido"); }
        Map<Long,BigDecimal> cantidades=new HashMap<>();
        for(var avance:solicitud.avances())
            if(cantidades.put(avance.operacionId(),avance.cantidad())!=null)
                throw new ValidationException("No repitas la misma operación");
        List<OrdenProduccionOperacionModel> solicitadas=new ArrayList<>(), registradas=new ArrayList<>();
        for(Long ordenId:operacionRepository.findOrdenIds(cantidades.keySet())) {
            OrdenProduccionModel orden=ordenRepository.findByIdForUpdate(ordenId)
                    .orElseThrow(()->new ResourceNotFoundException("Orden de producción no encontrada"));
            for(var operacion:operacionRepository.findByOrdenForUpdate(ordenId)) {
                BigDecimal cantidad=cantidades.get(operacion.getId());
                if(cantidad==null) continue;
                solicitadas.add(operacion);
                if(aplicar(orden,operacion,cantidad,solicitudId,solicitud.observaciones(),email,areaId)) registradas.add(operacion);
            }
        }
        if(solicitadas.size()!=cantidades.size()) throw new ResourceNotFoundException("Operación de producción no encontrada");
        registradas.forEach(operacion->notificarSiguiente(operacion.getDetalle().getOrden(),operacion));
        return solicitadas.stream().map(operacion->mapear(operacion,areaId)).toList();
    }

    /** Devuelve false si esta misma captura ya se había guardado. */
    private boolean aplicar(OrdenProduccionModel orden,OrdenProduccionOperacionModel operacion,BigDecimal cantidad,
            UUID solicitudId,String observaciones,String email,Long areaId) {
        String nombre=operacion.getNombreSnapshot();
        if(!esPropia(operacion,areaId)) throw new ValidationException(nombre+" no pertenece a tu área");
        String avanceId=UUID.nameUUIDFromBytes((solicitudId+":"+operacion.getId()).getBytes(StandardCharsets.UTF_8)).toString();
        var anterior=avanceRepository.findBySolicitudId(avanceId);
        if(anterior.isPresent()) {
            var evento=anterior.get();
            if(evento.getCantidad().compareTo(cantidad)!=0 || !evento.getUsuario().equals(email)
                    || !Objects.equals(evento.getObservaciones(),observaciones))
                throw new ValidationException("El identificador de avance ya se usó con otros datos");
            return false;
        }
        if(orden.getEstado()!=EstadoOrdenProduccion.LIBERADA && orden.getEstado()!=EstadoOrdenProduccion.EN_PROCESO)
            throw new ValidationException("La orden "+orden.getFolio()+" no acepta avances");
        if(operacion.getEstado()==EstadoOperacionProduccion.TERMINADA)
            throw new ValidationException(nombre+" ya terminó en "+orden.getFolio());
        BigDecimal disponible=disponible(operacion);
        if(cantidad.compareTo(disponible)>0)
            throw new ValidationException(nombre+" en "+orden.getFolio()+": sólo puedes registrar "
                    +disponible.stripTrailingZeros().toPlainString()+" según el paso anterior");
        BigDecimal planeada=operacion.getDetalle().getCantidadPlaneada();
        if(operacion.getFechaInicio()==null) operacion.setFechaInicio(LocalDateTime.now());
        operacion.setCantidadCompletada(operacion.getCantidadCompletada().add(cantidad));
        boolean terminada=operacion.getCantidadCompletada().compareTo(planeada)>=0;
        operacion.setEstado(terminada?EstadoOperacionProduccion.TERMINADA:EstadoOperacionProduccion.EN_PROCESO);
        if(terminada) operacion.setFechaFin(LocalDateTime.now());
        if(orden.getEstado()==EstadoOrdenProduccion.LIBERADA) orden.setEstado(EstadoOrdenProduccion.EN_PROCESO);
        orden.setActualizadoPor(email);
        avanceRepository.save(OrdenProduccionAvanceOperacionModel.builder()
                .operacionOrden(operacion).solicitudId(avanceId).cantidad(cantidad)
                .usuario(email).observaciones(observaciones).build());
        operacionRepository.save(operacion);
        ordenRepository.save(orden);
        return true;
    }

    private boolean esPropia(OrdenProduccionOperacionModel op,Long areaId) {
        return op.getAreaTrabajo()!=null && (areaId==null || op.getAreaTrabajo().getId().equals(areaId));
    }

    /** Medianoche en la planta, expresada en la hora del servidor, que guarda en UTC. */
    private LocalDateTime inicioDelDia(LocalDate dia) {
        return dia.atStartOfDay(PLANTA).withZoneSameInstant(ZoneId.systemDefault()).toLocalDateTime();
    }

    private AreaTrabajoModel areaUsuario(String email) {
        var usuario=usuarioRepository.findByEmail(email)
                .orElseThrow(()->new ResourceNotFoundException("Usuario no encontrado"));
        if(usuario.getEmpleado()==null || usuario.getEmpleado().getAreaTrabajo()==null
                || !Boolean.TRUE.equals(usuario.getEmpleado().getAreaTrabajo().getActivo()))
            throw new ValidationException("Tu usuario necesita un empleado con área de trabajo activa");
        return usuario.getEmpleado().getAreaTrabajo();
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

    private TrabajoAreaDTO mapear(OrdenProduccionOperacionModel op,Long areaId) {
        var detalle=op.getDetalle();
        var orden=detalle.getOrden();
        var materiales=detalle.getMateriales().stream()
                .map(item->new TrabajoAreaDTO.Material(item.getCodigoSnapshot(),item.getNombreSnapshot(),
                        item.getUnidadSnapshot(),item.getCantidadRequerida())).toList();
        return new TrabajoAreaDTO(op.getId(),orden.getId(),orden.getFolio(),
                orden.getPedidoVenta()==null?null:orden.getPedidoVenta().getFolio(),
                detalle.getId(),detalle.getSkuSnapshot(),detalle.getNombreSnapshot(),
                op.getAreaTrabajo()==null?null:op.getAreaTrabajo().getId(),op.getAreaNombreSnapshot(),op.getCentroTrabajoSnapshot(),
                op.getNombreSnapshot(),op.getSecuencia(),op.getEstado().name(),
                detalle.getCantidadPlaneada(),completada(op),disponible(op),
                op.getRepeticionesPlaneadas(),op.getInstruccionesSnapshot(),op.getCortesSnapshot(),
                op.getDoblecesSnapshot(),op.getCalidadSnapshot(),orden.getFechaCompromiso(),materiales,esPropia(op,areaId));
    }
}
