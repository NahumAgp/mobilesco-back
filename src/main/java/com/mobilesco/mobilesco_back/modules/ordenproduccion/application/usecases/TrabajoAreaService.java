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
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.Objects;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.mobilesco.mobilesco_back.modules.areatrabajo.domain.models.AreaTrabajoModel;
import com.mobilesco.mobilesco_back.modules.areatrabajo.infrastructure.in.api.dtos.EmpleadoOpcionDTO;
import com.mobilesco.mobilesco_back.modules.areatrabajo.infrastructure.out.persistence.repositories.AreaTrabajoRepository;
import com.mobilesco.mobilesco_back.modules.empleado.domain.models.EmpleadoModel;
import com.mobilesco.mobilesco_back.modules.empleado.infrastructure.out.persistence.repositories.EmpleadoRepository;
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
    private final AreaTrabajoRepository areaRepository;
    private final EmpleadoRepository empleadoRepository;

    /**
     * Áreas que el usuario ve y en las que registra; {@code null} es toda la planta.
     * Registra el responsable o suplente del área. Un área sin ninguno de los dos la registra cualquiera de ella.
     */
    record Alcance(String nombre, Set<Long> visibles, Set<Long> registrables) {
        static final Alcance PLANTA=new Alcance(null,null,null);
        boolean todas(){ return visibles==null; }
        Set<Long> ids(){ return todas()?Set.of(0L):visibles; }
        boolean ve(AreaTrabajoModel area){ return area!=null && (visibles==null || visibles.contains(area.getId())); }
        boolean registra(AreaTrabajoModel area){ return area!=null && (registrables==null || registrables.contains(area.getId())); }
    }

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
        Alcance alcance=alcance(email,todas);
        return operacionRepository.findTrabajoActivo(alcance.todas(),alcance.ids(),
                Set.of(EstadoOrdenProduccion.LIBERADA,EstadoOrdenProduccion.EN_PROCESO))
                .stream().map(operacion->mapear(operacion,alcance)).toList();
    }

    @Transactional(readOnly=true)
    public TrabajoAreaDTO.Resumen resumen(String email,boolean todas) {
        Alcance alcance=alcance(email,todas);
        LocalDate hoy=LocalDate.now(PLANTA);
        var recientes=avanceRepository.findRecientes(alcance.todas(),alcance.ids(),PageRequest.of(0,10)).stream().map(a->{
            var op=a.getOperacionOrden();
            return new TrabajoAreaDTO.Avance(a.getId(),op.getDetalle().getOrden().getFolio(),op.getDetalle().getNombreSnapshot(),
                op.getNombreSnapshot(),op.getAreaNombreSnapshot(),a.getCantidad(),a.getUsuario(),
                EmpleadoOpcionDTO.nombreCompleto(a.getEmpleado()),a.getObservaciones(),a.getFechaRegistro().atZone(ZoneId.systemDefault()).toInstant());
        }).toList();
        return new TrabajoAreaDTO.Resumen(alcance.nombre(),
                avanceRepository.sumarDesde(alcance.todas(),alcance.ids(),inicioDelDia(hoy)),
                avanceRepository.sumarDesde(alcance.todas(),alcance.ids(),inicioDelDia(hoy.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)))),
                recientes);
    }

    /**
     * Registra varias operaciones a la vez, en el orden de la ruta: lo capturado en un paso
     * cuenta como recibido para el siguiente. Si una cantidad no procede, no se guarda ninguna.
     */
    @Transactional
    public List<TrabajoAreaDTO> registrar(TrabajoAreaDTO.Registro solicitud,String email,boolean todas) {
        Alcance alcance=alcance(email,todas);
        EmpleadoModel trabajador=empleadoRepository.findById(solicitud.empleadoId())
                .filter(e->Boolean.TRUE.equals(e.getActivo()))
                .orElseThrow(()->new ValidationException("Elige un trabajador activo"));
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
                if(aplicar(orden,operacion,cantidad,solicitudId,solicitud.observaciones(),email,trabajador,alcance)) registradas.add(operacion);
            }
        }
        if(solicitadas.size()!=cantidades.size()) throw new ResourceNotFoundException("Operación de producción no encontrada");
        registradas.forEach(operacion->notificarSiguiente(operacion.getDetalle().getOrden(),operacion));
        return solicitadas.stream().map(operacion->mapear(operacion,alcance)).toList();
    }

    /** Devuelve false si esta misma captura ya se había guardado. */
    private boolean aplicar(OrdenProduccionModel orden,OrdenProduccionOperacionModel operacion,BigDecimal cantidad,
            UUID solicitudId,String observaciones,String email,EmpleadoModel trabajador,Alcance alcance) {
        String nombre=operacion.getNombreSnapshot();
        var area=operacion.getAreaTrabajo();
        if(!alcance.ve(area)) throw new ValidationException(nombre+" no pertenece a tu área");
        if(!alcance.registra(area))
            throw new ValidationException("Sólo el responsable de "+operacion.getAreaNombreSnapshot()+" registra sus avances");
        String avanceId=UUID.nameUUIDFromBytes((solicitudId+":"+operacion.getId()).getBytes(StandardCharsets.UTF_8)).toString();
        var anterior=avanceRepository.findBySolicitudId(avanceId);
        if(anterior.isPresent()) {
            var evento=anterior.get();
            if(evento.getCantidad().compareTo(cantidad)!=0 || !evento.getUsuario().equals(email)
                    || !Objects.equals(evento.getObservaciones(),observaciones)
                    || evento.getEmpleado()==null || !evento.getEmpleado().getId().equals(trabajador.getId()))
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
                .usuario(email).empleado(trabajador).observaciones(observaciones).build());
        operacionRepository.save(operacion);
        ordenRepository.save(orden);
        return true;
    }

    /** Trabajadores que pueden aparecer en un avance: los de las áreas que el usuario registra. */
    @Transactional(readOnly=true)
    public List<EmpleadoOpcionDTO> trabajadores(String email,boolean todas) {
        Alcance alcance=alcance(email,todas);
        var empleados=alcance.registrables()==null?empleadoRepository.findByActivo(true)
                :alcance.registrables().isEmpty()?List.<EmpleadoModel>of()
                :empleadoRepository.findByActivoTrueAndAreaTrabajoIdIn(alcance.registrables());
        return empleados.stream().map(EmpleadoOpcionDTO::de)
                .sorted(Comparator.comparing(EmpleadoOpcionDTO::nombre,String.CASE_INSENSITIVE_ORDER)).toList();
    }

    Alcance alcance(String email,boolean todas) {
        if(todas) return Alcance.PLANTA;
        var empleado=usuarioRepository.findByEmail(email)
                .orElseThrow(()->new ResourceNotFoundException("Usuario no encontrado")).getEmpleado();
        if(empleado==null) throw new ValidationException("Tu usuario necesita un empleado con área de trabajo activa");
        Set<Long> visibles=new LinkedHashSet<>(), registrables=new LinkedHashSet<>();
        List<String> nombres=new ArrayList<>();
        var propia=empleado.getAreaTrabajo();
        if(propia!=null && Boolean.TRUE.equals(propia.getActivo())) {
            visibles.add(propia.getId());
            nombres.add(propia.getNombre());
            if(!tieneResponsable(propia) || esResponsable(propia,empleado)) registrables.add(propia.getId());
        }
        for(var area:areaRepository.findACargoDe(empleado.getId())) {
            if(visibles.add(area.getId())) nombres.add(area.getNombre());
            registrables.add(area.getId());
        }
        if(visibles.isEmpty()) throw new ValidationException("Tu usuario necesita un empleado con área de trabajo activa");
        return new Alcance(String.join(", ",nombres),visibles,registrables);
    }

    /** Un responsable dado de baja no cuenta: el área vuelve a registrarse como si no tuviera. */
    private static boolean tieneResponsable(AreaTrabajoModel area) {
        return activo(area.getResponsable()) || activo(area.getSuplente());
    }

    private static boolean esResponsable(AreaTrabajoModel area,EmpleadoModel empleado) {
        return mismo(area.getResponsable(),empleado) || mismo(area.getSuplente(),empleado);
    }

    private static boolean activo(EmpleadoModel empleado) {
        return empleado!=null && Boolean.TRUE.equals(empleado.getActivo());
    }

    private static boolean mismo(EmpleadoModel a,EmpleadoModel b) {
        return a!=null && b!=null && a.getId()!=null && a.getId().equals(b.getId());
    }

    /** Medianoche en la planta, expresada en la hora del servidor, que guarda en UTC. */
    private LocalDateTime inicioDelDia(LocalDate dia) {
        return dia.atStartOfDay(PLANTA).withZoneSameInstant(ZoneId.systemDefault()).toLocalDateTime();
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

    private TrabajoAreaDTO mapear(OrdenProduccionOperacionModel op,Alcance alcance) {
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
                op.getDoblecesSnapshot(),op.getCalidadSnapshot(),orden.getFechaCompromiso(),materiales,
                alcance.ve(op.getAreaTrabajo()),alcance.registra(op.getAreaTrabajo()));
    }
}
