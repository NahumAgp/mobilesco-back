package com.mobilesco.mobilesco_back.modules.rh;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import lombok.RequiredArgsConstructor;

import com.mobilesco.mobilesco_back.modules.auth.domain.models.UsuarioModel;
import com.mobilesco.mobilesco_back.modules.auth.infrastructure.out.persistence.repositories.UsuarioRepository;
import com.mobilesco.mobilesco_back.modules.empleado.domain.models.EmpleadoModel;
import com.mobilesco.mobilesco_back.modules.empleado.infrastructure.out.persistence.repositories.EmpleadoRepository;
import com.mobilesco.mobilesco_back.modules.areatrabajo.infrastructure.out.persistence.repositories.AreaTrabajoRepository;
import com.mobilesco.mobilesco_back.modules.shared.application.exceptions.ResourceNotFoundException;
import com.mobilesco.mobilesco_back.modules.shared.application.exceptions.ValidationException;

@Service @RequiredArgsConstructor @Transactional
public class RhService {
    private final EmpleadoRepository empleados;
    private final UsuarioRepository usuarios;
    private final AreaTrabajoRepository areas;
    private final RhExpedienteRepository expedientes;
    private final RhContratoRepository contratos;
    private final RhTipoAusenciaRepository tipos;
    private final RhAsignacionRepository asignaciones;
    private final RhAusenciaRepository ausencias;
    private final RhAsistenciaRepository asistencias;
    private final RhFeriadoRepository feriados;
    private final RhVacanteRepository vacantes;
    private final RhCandidaturaRepository candidaturas;
    private final RhEvaluacionRepository evaluaciones;

    private EmpleadoModel empleado(Long id){
        return empleados.findById(id).orElseThrow(()->new ResourceNotFoundException("Empleado no encontrado"));
    }
    private EmpleadoModel bloquearEmpleado(Long id){
        return empleados.findByIdForUpdate(id).orElseThrow(()->new ResourceNotFoundException("Empleado no encontrado"));
    }
    public EmpleadoModel miEmpleado(String email){
        UsuarioModel usuario=usuarios.findOneByEmail(email)
            .orElseThrow(()->new ResourceNotFoundException("Usuario no encontrado"));
        if(usuario.getEmpleado()==null) throw new ValidationException("Tu cuenta no está vinculada a un empleado");
        return empleado(usuario.getEmpleado().getId());
    }
    private String texto(String s){return s==null||s.isBlank()?null:s.trim();}

    public Map<String,Object> resumen(){
        return Map.of("empleadosActivos",empleados.findByActivo(true).size(),
            "ausenciasPendientes",ausencias.findByEstadoOrderByFechaRegistroDesc("PENDIENTE").size(),
            "vacantesAbiertas",vacantes.findAll().stream().filter(v->"ABIERTA".equals(v.getEstado())).count(),
            "evaluacionesBorrador",evaluaciones.findAll().stream().filter(e->"BORRADOR".equals(e.getEstado())).count());
    }
    public List<Map<String,Object>> equipo(){
        return empleados.findAll().stream().map(e->{
            Map<String,Object> fila=new LinkedHashMap<>();
            fila.put("id",e.getId());fila.put("nombre",e.getNombre());
            fila.put("apellidoPaterno",e.getApellidoPaterno());fila.put("apellidoMaterno",e.getApellidoMaterno());
            fila.put("activo",e.getActivo());
            fila.put("areaTrabajoNombre",e.getAreaTrabajo()==null?null:e.getAreaTrabajo().getNombre());
            return fila;
        }).toList();
    }
    public List<RhExpediente> expedientes(){return expedientes.findAll();}
    public RhExpediente expediente(Long empleadoId){
        empleado(empleadoId);
        return expedientes.findByEmpleadoId(empleadoId).orElseGet(()->{
            RhExpediente nuevo=new RhExpediente();nuevo.setEmpleadoId(empleadoId);return nuevo;
        });
    }
    public RhExpediente guardarExpediente(Long empleadoId,RhRequests.Expediente dto){
        empleado(empleadoId);
        if(dto.jefeId()!=null){
            if(dto.jefeId().equals(empleadoId))throw new ValidationException("El empleado no puede ser su propio jefe");
            empleado(dto.jefeId());
        }
        RhExpediente e=expediente(empleadoId);
        e.setJefeId(dto.jefeId());e.setPuesto(texto(dto.puesto()));e.setFechaIngreso(dto.fechaIngreso());
        e.setContactoEmergencia(texto(dto.contactoEmergencia()));e.setTelefonoEmergencia(texto(dto.telefonoEmergencia()));
        e.setNotas(texto(dto.notas()));return expedientes.save(e);
    }

    public List<RhContrato> contratos(Long empleadoId){empleado(empleadoId);return contratos.findByEmpleadoIdOrderByFechaInicioDesc(empleadoId);}
    public RhContrato crearContrato(RhRequests.Contrato dto){
        empleado(dto.empleadoId());
        RhContrato c=new RhContrato();c.setEmpleadoId(dto.empleadoId());c.setEstado("BORRADOR");
        aplicarContrato(c,dto);return contratos.save(c);
    }
    public RhContrato actualizarContrato(Long id,RhRequests.Contrato dto){
        RhContrato c=contratos.findById(id).orElseThrow(()->new ResourceNotFoundException("Contrato no encontrado"));
        if(!"BORRADOR".equals(c.getEstado()))throw new ValidationException("Sólo se edita un contrato en borrador");
        if(!c.getEmpleadoId().equals(dto.empleadoId()))throw new ValidationException("No se puede reasignar el contrato a otra persona");
        aplicarContrato(c,dto);return contratos.save(c);
    }
    private void aplicarContrato(RhContrato c,RhRequests.Contrato dto){
        if(dto.fechaFin()!=null&&dto.fechaFin().isBefore(dto.fechaInicio()))throw new ValidationException("La fecha fin precede al inicio");
        if(dto.salario()!=null&&dto.salario().signum()<0)throw new ValidationException("El salario no puede ser negativo");
        c.setTipo(texto(dto.tipo()));
        c.setFechaInicio(dto.fechaInicio());c.setFechaFin(dto.fechaFin());c.setSalario(dto.salario());
        c.setPeriodicidad(texto(dto.periodicidad()));c.setNotas(texto(dto.notas()));
    }
    public RhContrato activarContrato(Long id){
        RhContrato c=contratos.findById(id).orElseThrow(()->new ResourceNotFoundException("Contrato no encontrado"));
        bloquearEmpleado(c.getEmpleadoId());
        if(!"BORRADOR".equals(c.getEstado()))throw new ValidationException("Sólo se activa un contrato en borrador");
        boolean traslape=contratos.findByEmpleadoIdOrderByFechaInicioDesc(c.getEmpleadoId()).stream()
            .filter(otro->Set.of("ACTIVO","FINALIZADO").contains(otro.getEstado()))
            .anyMatch(otro->!otro.getFechaInicio().isAfter(c.getFechaFin()==null?LocalDate.MAX:c.getFechaFin())
                && !c.getFechaInicio().isAfter(otro.getFechaFin()==null?LocalDate.MAX:otro.getFechaFin()));
        if(traslape)throw new ValidationException("Ya existe un contrato en ese periodo");
        c.setEstado("ACTIVO");return contratos.save(c);
    }
    public RhContrato finalizarContrato(Long id,LocalDate fechaFin){
        RhContrato c=contratos.findById(id).orElseThrow(()->new ResourceNotFoundException("Contrato no encontrado"));
        bloquearEmpleado(c.getEmpleadoId());
        if(!"ACTIVO".equals(c.getEstado()))throw new ValidationException("El contrato no está activo");
        if(fechaFin==null||fechaFin.isBefore(c.getFechaInicio()))throw new ValidationException("Fecha fin inválida");
        c.setFechaFin(fechaFin);c.setEstado("FINALIZADO");return contratos.save(c);
    }

    public List<RhTipoAusencia> tipos(){return tipos.findAll();}
    public RhTipoAusencia crearTipo(RhRequests.TipoAusencia dto){
        boolean repetido=tipos.findAll().stream().anyMatch(t->t.getCodigo().equalsIgnoreCase(dto.codigo().trim()));
        if(repetido)throw new ValidationException("El código de ausencia ya existe");
        return guardarTipo(new RhTipoAusencia(),dto);
    }
    public RhTipoAusencia actualizarTipo(Long id,RhRequests.TipoAusencia dto){
        RhTipoAusencia tipo=tipos.findById(id).orElseThrow(()->new ResourceNotFoundException("Tipo de ausencia no encontrado"));
        if(!tipo.getCodigo().equalsIgnoreCase(dto.codigo().trim()))throw new ValidationException("No se puede cambiar el código de un tipo existente");
        if((tipo.isRequiereSaldo()!=dto.requiereSaldo()||tipo.isDiasNaturales()!=dto.diasNaturales())
                && ausencias.findAll().stream().anyMatch(a->id.equals(a.getTipoId())))
            throw new ValidationException("No se puede cambiar el cálculo de un tipo con solicitudes registradas");
        return guardarTipo(tipo,dto);
    }
    private RhTipoAusencia guardarTipo(RhTipoAusencia tipo,RhRequests.TipoAusencia dto){
        tipo.setCodigo(dto.codigo().trim().toUpperCase(Locale.ROOT));tipo.setNombre(dto.nombre().trim());
        tipo.setRequiereSaldo(dto.requiereSaldo());tipo.setDiasNaturales(dto.diasNaturales());
        tipo.setPagada(dto.pagada());tipo.setActivo(dto.activo());return tipos.save(tipo);
    }
    public List<RhFeriado> feriados(){return feriados.findAll();}
    public RhFeriado crearFeriado(RhRequests.Feriado dto){
        if(feriados.findByFechaBetween(dto.fecha(),dto.fecha()).stream().findAny().isPresent())
            throw new ValidationException("Ya existe un feriado en esa fecha");
        RhFeriado f=new RhFeriado();f.setFecha(dto.fecha());f.setNombre(texto(dto.nombre()));return feriados.save(f);
    }
    public List<RhAsignacion> asignaciones(Long empleadoId){empleado(empleadoId);return asignaciones.findByEmpleadoIdOrderByFechaRegistroDesc(empleadoId);}
    public RhAsignacion asignar(RhRequests.Asignacion dto,String actor){
        empleado(dto.empleadoId());
        if(!tipo(dto.tipoId()).isRequiereSaldo())throw new ValidationException("Este tipo no utiliza asignaciones de días");
        if(dto.dias().signum()<=0)throw new ValidationException("Los días deben ser positivos");
        RhAsignacion a=new RhAsignacion();a.setEmpleadoId(dto.empleadoId());a.setTipoId(dto.tipoId());
        a.setEjercicio(dto.ejercicio());a.setDias(dto.dias().setScale(2,RoundingMode.HALF_UP));
        a.setMotivo(texto(dto.motivo()));a.setCreadoPor(actor);return asignaciones.save(a);
    }
    private RhTipoAusencia tipo(Long id){
        return tipos.findById(id).filter(RhTipoAusencia::isActivo)
            .orElseThrow(()->new ValidationException("Tipo de ausencia no disponible"));
    }
    private BigDecimal saldo(Long empleadoId,Long tipoId,int ejercicio){
        BigDecimal concedidos=asignaciones.findByEmpleadoIdOrderByFechaRegistroDesc(empleadoId).stream()
            .filter(a->a.getTipoId().equals(tipoId)&&a.getEjercicio()==ejercicio)
            .map(RhAsignacion::getDias).reduce(BigDecimal.ZERO,BigDecimal::add);
        BigDecimal usados=ausencias.findByEmpleadoIdOrderByFechaRegistroDesc(empleadoId).stream()
            .filter(a->a.getTipoId().equals(tipoId)&&a.getDesde().getYear()==ejercicio&&"APROBADA".equals(a.getEstado()))
            .map(RhAusencia::getDias).reduce(BigDecimal.ZERO,BigDecimal::add);
        return concedidos.subtract(usados);
    }
    public List<Map<String,Object>> saldos(Long empleadoId,int ejercicio){
        empleado(empleadoId);
        return tipos.findAll().stream().filter(RhTipoAusencia::isActivo).map(t->{
            Map<String,Object> fila=new LinkedHashMap<>();
            fila.put("tipoId",t.getId());fila.put("nombre",t.getNombre());fila.put("requiereSaldo",t.isRequiereSaldo());
            fila.put("diasDisponibles",t.isRequiereSaldo()?saldo(empleadoId,t.getId(),ejercicio):null);
            return fila;
        }).toList();
    }
    private BigDecimal diasAusencia(LocalDate desde,LocalDate hasta,boolean naturales){
        if(desde==null||hasta==null||hasta.isBefore(desde)||ChronoUnit.DAYS.between(desde,hasta)>366)
            throw new ValidationException("El rango de fechas debe ser válido y no superar un año");
        Set<LocalDate> festivos=naturales?Set.of():new HashSet<>(feriados.findByFechaBetween(desde,hasta).stream().map(RhFeriado::getFecha).toList());
        long dias=desde.datesUntil(hasta.plusDays(1))
            .filter(d->naturales||(d.getDayOfWeek()!=DayOfWeek.SATURDAY&&d.getDayOfWeek()!=DayOfWeek.SUNDAY&&!festivos.contains(d))).count();
        if(dias==0)throw new ValidationException("El periodo no contiene días hábiles");
        return BigDecimal.valueOf(dias).setScale(2);
    }
    public List<RhAusencia> ausencias(Long empleadoId){empleado(empleadoId);return ausencias.findByEmpleadoIdOrderByFechaRegistroDesc(empleadoId);}
    public List<RhAusencia> pendientes(){return ausencias.findByEstadoOrderByFechaRegistroDesc("PENDIENTE");}
    public RhAusencia solicitar(Long empleadoId,RhRequests.Ausencia dto,String actor){
        EmpleadoModel e=bloquearEmpleado(empleadoId);
        if(!Boolean.TRUE.equals(e.getActivo()))throw new ValidationException("El empleado está inactivo");
        RhTipoAusencia t=tipo(dto.tipoId());BigDecimal dias=diasAusencia(dto.desde(),dto.hasta(),t.isDiasNaturales());
        if(t.isRequiereSaldo()&&dto.desde().getYear()!=dto.hasta().getYear())
            throw new ValidationException("Divide la solicitud entre ejercicios para revisar el saldo");
        boolean traslape=ausencias.findByEmpleadoIdOrderByFechaRegistroDesc(empleadoId).stream()
            .filter(a->Set.of("PENDIENTE","APROBADA").contains(a.getEstado()))
            .anyMatch(a->!a.getHasta().isBefore(dto.desde())&&!a.getDesde().isAfter(dto.hasta()));
        if(traslape)throw new ValidationException("Ya existe una ausencia pendiente o aprobada en esas fechas");
        RhAusencia a=new RhAusencia();a.setEmpleadoId(empleadoId);a.setTipoId(t.getId());
        a.setDesde(dto.desde());a.setHasta(dto.hasta());a.setDias(dias);a.setEstado("PENDIENTE");
        a.setMotivo(texto(dto.motivo()));a.setCreadoPor(actor);return ausencias.save(a);
    }
    public RhAusencia resolver(Long id,RhRequests.Decision dto,String actor){
        RhAusencia a=ausencias.findById(id).orElseThrow(()->new ResourceNotFoundException("Solicitud no encontrada"));
        bloquearEmpleado(a.getEmpleadoId());
        if(!"PENDIENTE".equals(a.getEstado()))throw new ValidationException("La solicitud ya fue resuelta");
        String destino=dto.estado().toUpperCase(Locale.ROOT);
        if(!Set.of("APROBADA","RECHAZADA").contains(destino))throw new ValidationException("Resolución inválida");
        RhTipoAusencia t=tipos.findById(a.getTipoId())
            .orElseThrow(()->new ResourceNotFoundException("Tipo de ausencia no encontrado"));
        if("APROBADA".equals(destino)&&t.isRequiereSaldo()
                && saldo(a.getEmpleadoId(),a.getTipoId(),a.getDesde().getYear()).compareTo(a.getDias())<0)
            throw new ValidationException("Saldo de días insuficiente");
        a.setEstado(destino);a.setComentarioResolucion(texto(dto.comentario()));
        a.setResueltoPor(actor);a.setFechaResolucion(LocalDateTime.now());return ausencias.save(a);
    }
    public RhAusencia cancelar(Long id,String actor,boolean gestor){
        RhAusencia a=ausencias.findById(id).orElseThrow(()->new ResourceNotFoundException("Solicitud no encontrada"));
        bloquearEmpleado(a.getEmpleadoId());
        if(!gestor&&!miEmpleado(actor).getId().equals(a.getEmpleadoId()))throw new ValidationException("No puedes cancelar la solicitud de otro empleado");
        if(!"PENDIENTE".equals(a.getEstado())&&!(gestor&&"APROBADA".equals(a.getEstado())))
            throw new ValidationException("La solicitud ya no puede cancelarse");
        a.setEstado("CANCELADA");a.setResueltoPor(actor);a.setFechaResolucion(LocalDateTime.now());return ausencias.save(a);
    }

    public List<RhAsistencia> asistencias(Long empleadoId){empleado(empleadoId);return asistencias.findByEmpleadoIdOrderByEntradaDesc(empleadoId);}
    public RhAsistencia marcarEntrada(String actor){
        Long id=miEmpleado(actor).getId();
        if(!Boolean.TRUE.equals(bloquearEmpleado(id).getActivo()))throw new ValidationException("El empleado está inactivo");
        if(asistencias.findFirstByEmpleadoIdAndSalidaIsNullOrderByEntradaDesc(id).isPresent())
            throw new ValidationException("Ya hay una entrada sin salida");
        RhAsistencia a=new RhAsistencia();a.setEmpleadoId(id);a.setEntrada(LocalDateTime.now());
        a.setOrigen("USUARIO");a.setRegistradoPor(actor);return asistencias.save(a);
    }
    public RhAsistencia marcarSalida(String actor){
        Long id=miEmpleado(actor).getId();bloquearEmpleado(id);
        RhAsistencia a=asistencias.findFirstByEmpleadoIdAndSalidaIsNullOrderByEntradaDesc(id)
            .orElseThrow(()->new ValidationException("No hay una entrada abierta"));
        LocalDateTime salida=LocalDateTime.now();
        if(!salida.isAfter(a.getEntrada()))salida=a.getEntrada().plusNanos(1);
        a.setSalida(salida);return asistencias.save(a);
    }
    public RhAsistencia corregirAsistencia(Long id,LocalDateTime entrada,LocalDateTime salida,String nota,String actor){
        RhAsistencia a=asistencias.findById(id).orElseThrow(()->new ResourceNotFoundException("Asistencia no encontrada"));
        bloquearEmpleado(a.getEmpleadoId());
        if(entrada==null||salida==null||!salida.isAfter(entrada))throw new ValidationException("Entrada y salida inválidas");
        if(texto(nota)==null)throw new ValidationException("La corrección necesita una justificación");
        boolean traslape=asistencias.findByEmpleadoIdOrderByEntradaDesc(a.getEmpleadoId()).stream()
            .filter(otra->!otra.getId().equals(id))
            .anyMatch(otra->entrada.isBefore(otra.getSalida()==null?LocalDateTime.MAX:otra.getSalida())&&salida.isAfter(otra.getEntrada()));
        if(traslape)throw new ValidationException("La asistencia se superpone con otro registro");
        a.setEntrada(entrada);a.setSalida(salida);a.setOrigen("CORRECCION");a.setNota(texto(nota));a.setRegistradoPor(actor);
        return asistencias.save(a);
    }

    public List<RhVacante> vacantes(){return vacantes.findAll();}
    public RhVacante crearVacante(RhRequests.Vacante dto){
        if(dto.areaTrabajoId()!=null&&!areas.existsById(dto.areaTrabajoId()))throw new ValidationException("Área de trabajo no encontrada");
        RhVacante v=new RhVacante();v.setTitulo(texto(dto.titulo()));v.setAreaTrabajoId(dto.areaTrabajoId());
        v.setDescripcion(texto(dto.descripcion()));v.setEstado("ABIERTA");v.setFechaApertura(LocalDate.now());return vacantes.save(v);
    }
    public RhVacante cerrarVacante(Long id){
        RhVacante v=vacantes.findById(id).orElseThrow(()->new ResourceNotFoundException("Vacante no encontrada"));
        if(!"ABIERTA".equals(v.getEstado()))throw new ValidationException("La vacante ya está cerrada");
        v.setEstado("CERRADA");v.setFechaCierre(LocalDate.now());return vacantes.save(v);
    }
    public List<RhCandidatura> candidaturas(Long vacanteId){
        if(!vacantes.existsById(vacanteId))throw new ResourceNotFoundException("Vacante no encontrada");
        return candidaturas.findByVacanteIdOrderByFechaRegistroDesc(vacanteId);
    }
    public RhCandidatura postular(Long vacanteId,RhRequests.Candidatura dto){
        RhVacante v=vacantes.findById(vacanteId).orElseThrow(()->new ResourceNotFoundException("Vacante no encontrada"));
        if(!"ABIERTA".equals(v.getEstado()))throw new ValidationException("La vacante está cerrada");
        RhCandidatura c=new RhCandidatura();c.setVacanteId(vacanteId);c.setNombre(texto(dto.nombre()));
        c.setEmail(texto(dto.email()));c.setTelefono(texto(dto.telefono()));c.setNotas(texto(dto.notas()));
        c.setEtapa("NUEVA");return candidaturas.save(c);
    }
    public RhCandidatura moverCandidatura(Long id,String etapa){
        RhCandidatura c=candidaturas.findById(id).orElseThrow(()->new ResourceNotFoundException("Candidatura no encontrada"));
        RhVacante v=vacantes.findById(c.getVacanteId()).orElseThrow(()->new ResourceNotFoundException("Vacante no encontrada"));
        if(!"ABIERTA".equals(v.getEstado())||Set.of("CONTRATADA","DESCARTADA").contains(c.getEtapa()))
            throw new ValidationException("La candidatura ya no admite cambios");
        String destino=etapa.toUpperCase(Locale.ROOT);
        if(!Set.of("REVISION","ENTREVISTA","OFERTA","CONTRATADA","DESCARTADA").contains(destino))
            throw new ValidationException("Etapa inválida");
        c.setEtapa(destino);return candidaturas.save(c);
    }

    public List<RhEvaluacion> evaluaciones(Long empleadoId){empleado(empleadoId);return evaluaciones.findByEmpleadoIdOrderByPeriodoDesdeDesc(empleadoId);}
    public RhEvaluacion crearEvaluacion(RhRequests.Evaluacion dto,String actor){
        empleado(dto.empleadoId());
        RhEvaluacion e=new RhEvaluacion();e.setEmpleadoId(dto.empleadoId());e.setEstado("BORRADOR");e.setEvaluador(actor);
        aplicarEvaluacion(e,dto);return evaluaciones.save(e);
    }
    public RhEvaluacion actualizarEvaluacion(Long id,RhRequests.Evaluacion dto){
        RhEvaluacion e=evaluaciones.findById(id).orElseThrow(()->new ResourceNotFoundException("Evaluación no encontrada"));
        if(!"BORRADOR".equals(e.getEstado()))throw new ValidationException("La evaluación ya está finalizada");
        if(!e.getEmpleadoId().equals(dto.empleadoId()))throw new ValidationException("No se puede reasignar la evaluación");
        aplicarEvaluacion(e,dto);return evaluaciones.save(e);
    }
    private void aplicarEvaluacion(RhEvaluacion e,RhRequests.Evaluacion dto){
        if(dto.periodoHasta().isBefore(dto.periodoDesde()))throw new ValidationException("Periodo inválido");
        e.setPeriodoDesde(dto.periodoDesde());
        e.setPeriodoHasta(dto.periodoHasta());e.setObjetivos(texto(dto.objetivos()));
        e.setComentarios(texto(dto.comentarios()));e.setCalificacion(dto.calificacion());
    }
    public RhEvaluacion finalizarEvaluacion(Long id){
        RhEvaluacion e=evaluaciones.findById(id).orElseThrow(()->new ResourceNotFoundException("Evaluación no encontrada"));
        if(!"BORRADOR".equals(e.getEstado()))throw new ValidationException("La evaluación ya está finalizada");
        if(e.getCalificacion()==null)throw new ValidationException("Captura la calificación antes de finalizar");
        e.setEstado("FINALIZADA");return evaluaciones.save(e);
    }
}
