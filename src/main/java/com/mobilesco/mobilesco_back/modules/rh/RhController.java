package com.mobilesco.mobilesco_back.modules.rh;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.List;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController @RequestMapping("/api/v1/rh") @RequiredArgsConstructor
public class RhController {
    private final RhService service;

    @GetMapping("/me") @PreAuthorize("isAuthenticated()")
    public Map<String,Object> miRh(Authentication auth){
        var empleado=service.miEmpleado(auth.getName());
        Map<String,Object> respuesta=new LinkedHashMap<>();
        respuesta.put("empleadoId",empleado.getId());
        respuesta.put("nombre",empleado.getNombre()+" "+empleado.getApellidoPaterno());
        var expediente=service.expediente(empleado.getId());
        Map<String,Object> datosLaborales=new LinkedHashMap<>();
        datosLaborales.put("puesto",expediente.getPuesto());
        datosLaborales.put("fechaIngreso",expediente.getFechaIngreso());
        datosLaborales.put("jefeId",expediente.getJefeId());
        datosLaborales.put("contactoEmergencia",expediente.getContactoEmergencia());
        datosLaborales.put("telefonoEmergencia",expediente.getTelefonoEmergencia());
        respuesta.put("expediente",datosLaborales);
        respuesta.put("contratos",service.contratos(empleado.getId()));
        respuesta.put("saldos",service.saldos(empleado.getId(),LocalDate.now().getYear()));
        respuesta.put("ausencias",service.ausencias(empleado.getId()));
        respuesta.put("asistencias",service.asistencias(empleado.getId()));
        respuesta.put("evaluaciones",service.evaluaciones(empleado.getId()).stream()
            .filter(e->"FINALIZADA".equals(e.getEstado())).toList());
        return respuesta;
    }
    @PostMapping("/me/ausencias") @PreAuthorize("isAuthenticated()")
    public RhAusencia solicitar(@Valid @RequestBody RhRequests.Ausencia dto,Authentication auth){
        return service.solicitar(service.miEmpleado(auth.getName()).getId(),dto,auth.getName());
    }
    @GetMapping("/me/tipos-ausencia") @PreAuthorize("isAuthenticated()")
    public List<RhTipoAusencia> misTipos(){return service.tipos().stream().filter(RhTipoAusencia::isActivo).toList();}
    @PostMapping("/me/ausencias/{id}/cancelar") @PreAuthorize("isAuthenticated()")
    public RhAusencia cancelarPropia(@PathVariable Long id,Authentication auth){return service.cancelar(id,auth.getName(),false);}
    @PostMapping("/me/asistencia/entrada") @PreAuthorize("isAuthenticated()")
    public RhAsistencia entrada(Authentication auth){return service.marcarEntrada(auth.getName());}
    @PostMapping("/me/asistencia/salida") @PreAuthorize("isAuthenticated()")
    public RhAsistencia salida(Authentication auth){return service.marcarSalida(auth.getName());}

    @GetMapping("/resumen") @PreAuthorize("hasAuthority('VIEW_HR')")
    public Map<String,Object> resumen(){return service.resumen();}
    @GetMapping("/equipo") @PreAuthorize("hasAuthority('VIEW_HR')")
    public List<Map<String,Object>> equipo(){return service.equipo();}
    @GetMapping("/expedientes") @PreAuthorize("hasAuthority('VIEW_HR')")
    public List<RhExpediente> expedientes(){return service.expedientes();}
    @GetMapping("/empleados/{id}/expediente") @PreAuthorize("hasAuthority('VIEW_HR')")
    public RhExpediente expediente(@PathVariable Long id){return service.expediente(id);}
    @PutMapping("/empleados/{id}/expediente") @PreAuthorize("hasAuthority('VIEW_HR') and hasAuthority('ACTION_HR_MANAGE')")
    public RhExpediente expediente(@PathVariable Long id,@Valid @RequestBody RhRequests.Expediente dto){return service.guardarExpediente(id,dto);}
    @GetMapping("/empleados/{id}/contratos") @PreAuthorize("hasAuthority('VIEW_HR')")
    public List<RhContrato> contratos(@PathVariable Long id){return service.contratos(id);}
    @PostMapping("/contratos") @PreAuthorize("hasAuthority('VIEW_HR') and hasAuthority('ACTION_HR_MANAGE')")
    public RhContrato contrato(@Valid @RequestBody RhRequests.Contrato dto){return service.crearContrato(dto);}
    @PutMapping("/contratos/{id}") @PreAuthorize("hasAuthority('VIEW_HR') and hasAuthority('ACTION_HR_MANAGE')")
    public RhContrato actualizarContrato(@PathVariable Long id,@Valid @RequestBody RhRequests.Contrato dto){return service.actualizarContrato(id,dto);}
    @PostMapping("/contratos/{id}/activar") @PreAuthorize("hasAuthority('VIEW_HR') and hasAuthority('ACTION_HR_MANAGE')")
    public RhContrato activarContrato(@PathVariable Long id){return service.activarContrato(id);}
    @PostMapping("/contratos/{id}/finalizar") @PreAuthorize("hasAuthority('VIEW_HR') and hasAuthority('ACTION_HR_MANAGE')")
    public RhContrato finalizarContrato(@PathVariable Long id,@RequestParam LocalDate fechaFin){return service.finalizarContrato(id,fechaFin);}

    @GetMapping("/tipos-ausencia") @PreAuthorize("hasAuthority('VIEW_HR')")
    public List<RhTipoAusencia> tipos(){return service.tipos();}
    @PostMapping("/tipos-ausencia") @PreAuthorize("hasAuthority('VIEW_HR') and hasAuthority('ACTION_HR_MANAGE')")
    public RhTipoAusencia crearTipo(@Valid @RequestBody RhRequests.TipoAusencia dto){return service.crearTipo(dto);}
    @PutMapping("/tipos-ausencia/{id}") @PreAuthorize("hasAuthority('VIEW_HR') and hasAuthority('ACTION_HR_MANAGE')")
    public RhTipoAusencia actualizarTipo(@PathVariable Long id,@Valid @RequestBody RhRequests.TipoAusencia dto){return service.actualizarTipo(id,dto);}
    @GetMapping("/feriados") @PreAuthorize("hasAuthority('VIEW_HR')")
    public List<RhFeriado> feriados(){return service.feriados();}
    @PostMapping("/feriados") @PreAuthorize("hasAuthority('VIEW_HR') and hasAuthority('ACTION_HR_MANAGE')")
    public RhFeriado feriado(@Valid @RequestBody RhRequests.Feriado dto){return service.crearFeriado(dto);}
    @GetMapping("/empleados/{id}/saldos") @PreAuthorize("hasAuthority('VIEW_HR')")
    public List<Map<String,Object>> saldos(@PathVariable Long id,@RequestParam int ejercicio){return service.saldos(id,ejercicio);}
    @GetMapping("/empleados/{id}/asignaciones") @PreAuthorize("hasAuthority('VIEW_HR')")
    public List<RhAsignacion> asignaciones(@PathVariable Long id){return service.asignaciones(id);}
    @PostMapping("/asignaciones") @PreAuthorize("hasAuthority('VIEW_HR') and hasAuthority('ACTION_HR_MANAGE')")
    public RhAsignacion asignar(@Valid @RequestBody RhRequests.Asignacion dto,Authentication auth){return service.asignar(dto,auth.getName());}
    @GetMapping("/ausencias/pendientes") @PreAuthorize("hasAuthority('VIEW_HR')")
    public List<RhAusencia> pendientes(){return service.pendientes();}
    @GetMapping("/empleados/{id}/ausencias") @PreAuthorize("hasAuthority('VIEW_HR')")
    public List<RhAusencia> ausencias(@PathVariable Long id){return service.ausencias(id);}
    @PostMapping("/empleados/{id}/ausencias") @PreAuthorize("hasAuthority('VIEW_HR') and hasAuthority('ACTION_HR_MANAGE')")
    public RhAusencia ausencia(@PathVariable Long id,@Valid @RequestBody RhRequests.Ausencia dto,Authentication auth){return service.solicitar(id,dto,auth.getName());}
    @PostMapping("/ausencias/{id}/resolver") @PreAuthorize("hasAuthority('VIEW_HR') and hasAuthority('ACTION_HR_APPROVE')")
    public RhAusencia resolver(@PathVariable Long id,@Valid @RequestBody RhRequests.Decision dto,Authentication auth){return service.resolver(id,dto,auth.getName());}
    @PostMapping("/ausencias/{id}/cancelar") @PreAuthorize("hasAuthority('VIEW_HR') and hasAuthority('ACTION_HR_APPROVE')")
    public RhAusencia cancelar(@PathVariable Long id,Authentication auth){return service.cancelar(id,auth.getName(),true);}

    @GetMapping("/empleados/{id}/asistencias") @PreAuthorize("hasAuthority('VIEW_HR')")
    public List<RhAsistencia> asistencias(@PathVariable Long id){return service.asistencias(id);}
    public record CorreccionAsistencia(LocalDateTime entrada,LocalDateTime salida,String nota){}
    @PutMapping("/asistencias/{id}") @PreAuthorize("hasAuthority('VIEW_HR') and hasAuthority('ACTION_HR_MANAGE')")
    public RhAsistencia corregir(@PathVariable Long id,@RequestBody CorreccionAsistencia dto,Authentication auth){
        return service.corregirAsistencia(id,dto.entrada(),dto.salida(),dto.nota(),auth.getName());
    }

    @GetMapping("/vacantes") @PreAuthorize("hasAuthority('VIEW_HR')")
    public List<RhVacante> vacantes(){return service.vacantes();}
    @PostMapping("/vacantes") @PreAuthorize("hasAuthority('VIEW_HR') and hasAuthority('ACTION_HR_MANAGE')")
    public RhVacante vacante(@Valid @RequestBody RhRequests.Vacante dto){return service.crearVacante(dto);}
    @PostMapping("/vacantes/{id}/cerrar") @PreAuthorize("hasAuthority('VIEW_HR') and hasAuthority('ACTION_HR_MANAGE')")
    public RhVacante cerrarVacante(@PathVariable Long id){return service.cerrarVacante(id);}
    @GetMapping("/vacantes/{id}/candidaturas") @PreAuthorize("hasAuthority('VIEW_HR')")
    public List<RhCandidatura> candidaturas(@PathVariable Long id){return service.candidaturas(id);}
    @PostMapping("/vacantes/{id}/candidaturas") @PreAuthorize("hasAuthority('VIEW_HR') and hasAuthority('ACTION_HR_MANAGE')")
    public RhCandidatura postular(@PathVariable Long id,@Valid @RequestBody RhRequests.Candidatura dto){return service.postular(id,dto);}
    public record CambioEtapa(@jakarta.validation.constraints.NotBlank String etapa){}
    @PostMapping("/candidaturas/{id}/etapa") @PreAuthorize("hasAuthority('VIEW_HR') and hasAuthority('ACTION_HR_MANAGE')")
    public RhCandidatura mover(@PathVariable Long id,@Valid @RequestBody CambioEtapa dto){return service.moverCandidatura(id,dto.etapa());}

    @GetMapping("/empleados/{id}/evaluaciones") @PreAuthorize("hasAuthority('VIEW_HR')")
    public List<RhEvaluacion> evaluaciones(@PathVariable Long id){return service.evaluaciones(id);}
    @PostMapping("/evaluaciones") @PreAuthorize("hasAuthority('VIEW_HR') and hasAuthority('ACTION_HR_MANAGE')")
    public RhEvaluacion evaluar(@Valid @RequestBody RhRequests.Evaluacion dto,Authentication auth){return service.crearEvaluacion(dto,auth.getName());}
    @PutMapping("/evaluaciones/{id}") @PreAuthorize("hasAuthority('VIEW_HR') and hasAuthority('ACTION_HR_MANAGE')")
    public RhEvaluacion actualizarEvaluacion(@PathVariable Long id,@Valid @RequestBody RhRequests.Evaluacion dto){return service.actualizarEvaluacion(id,dto);}
    @PostMapping("/evaluaciones/{id}/finalizar") @PreAuthorize("hasAuthority('VIEW_HR') and hasAuthority('ACTION_HR_MANAGE')")
    public RhEvaluacion finalizar(@PathVariable Long id){return service.finalizarEvaluacion(id);}
}
