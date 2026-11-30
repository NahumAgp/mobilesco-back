package com.mobilesco.mobilesco_back.modules.rh.infrastructure.in.api.dtos;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import com.mobilesco.mobilesco_back.modules.empleado.domain.models.EmpleadoModel;
import com.mobilesco.mobilesco_back.modules.rh.domain.enums.*;
import com.mobilesco.mobilesco_back.modules.rh.domain.models.*;

/**
 * Respuestas de la API de RH. Los nombres de campo son los mismos que exponían
 * las entidades en la v1, para no romper al frontend.
 */
public final class RhResponses {
    private RhResponses() {}

    public record Resumen(long empleadosActivos, long ausenciasPendientes, long vacantesAbiertas,
            long evaluacionesBorrador) {}

    public record MiembroEquipo(Long id, String nombre, String apellidoPaterno, String apellidoMaterno,
            Boolean activo, String areaTrabajoNombre) {
        public static MiembroEquipo de(EmpleadoModel e) {
            return new MiembroEquipo(e.getId(), e.getNombre(), e.getApellidoPaterno(), e.getApellidoMaterno(),
                    e.getActivo(), e.getAreaTrabajo() == null ? null : e.getAreaTrabajo().getNombre());
        }
    }

    public record Expediente(Long id, Long empleadoId, Long jefeId, String puesto, LocalDate fechaIngreso,
            String contactoEmergencia, String telefonoEmergencia, String notas) {
        public static Expediente de(RhExpediente e) {
            return new Expediente(e.getId(), e.getEmpleadoId(), e.getJefeId(), e.getPuesto(), e.getFechaIngreso(),
                    e.getContactoEmergencia(), e.getTelefonoEmergencia(), e.getNotas());
        }
    }

    /** Vista del expediente para la propia persona: sin notas internas. */
    public record DatosLaborales(String puesto, LocalDate fechaIngreso, Long jefeId, String contactoEmergencia,
            String telefonoEmergencia) {
        public static DatosLaborales de(RhExpediente e) {
            return new DatosLaborales(e.getPuesto(), e.getFechaIngreso(), e.getJefeId(), e.getContactoEmergencia(),
                    e.getTelefonoEmergencia());
        }
    }

    public record Contrato(Long id, Long empleadoId, String tipo, LocalDate fechaInicio, LocalDate fechaFin,
            BigDecimal salario, String periodicidad, EstadoContrato estado, String notas, LocalDateTime fechaRegistro) {
        public static Contrato de(RhContrato c) {
            return new Contrato(c.getId(), c.getEmpleadoId(), c.getTipo(), c.getFechaInicio(), c.getFechaFin(),
                    c.getSalario(), c.getPeriodicidad(), c.getEstado(), c.getNotas(), c.getFechaRegistro());
        }
    }

    public record TipoAusencia(Long id, String codigo, String nombre, boolean requiereSaldo, boolean diasNaturales,
            boolean pagada, boolean activo) {
        public static TipoAusencia de(RhTipoAusencia t) {
            return new TipoAusencia(t.getId(), t.getCodigo(), t.getNombre(), t.isRequiereSaldo(), t.isDiasNaturales(),
                    t.isPagada(), t.isActivo());
        }
    }

    public record Feriado(Long id, LocalDate fecha, String nombre) {
        public static Feriado de(RhFeriado f) {
            return new Feriado(f.getId(), f.getFecha(), f.getNombre());
        }
    }

    public record Asignacion(Long id, Long empleadoId, Long tipoId, Integer ejercicio, BigDecimal dias, String motivo,
            String creadoPor, LocalDateTime fechaRegistro) {
        public static Asignacion de(RhAsignacion a) {
            return new Asignacion(a.getId(), a.getEmpleadoId(), a.getTipoId(), a.getEjercicio(), a.getDias(),
                    a.getMotivo(), a.getCreadoPor(), a.getFechaRegistro());
        }
    }

    /** diasDisponibles es nulo cuando el tipo no lleva saldo. */
    public record Saldo(Long tipoId, String nombre, boolean requiereSaldo, BigDecimal diasDisponibles) {}

    public record Ausencia(Long id, Long empleadoId, Long tipoId, LocalDate desde, LocalDate hasta, BigDecimal dias,
            EstadoAusencia estado, String motivo, String comentarioResolucion, String creadoPor, String resueltoPor,
            LocalDateTime fechaResolucion, LocalDateTime fechaRegistro) {
        public static Ausencia de(RhAusencia a) {
            return new Ausencia(a.getId(), a.getEmpleadoId(), a.getTipoId(), a.getDesde(), a.getHasta(), a.getDias(),
                    a.getEstado(), a.getMotivo(), a.getComentarioResolucion(), a.getCreadoPor(), a.getResueltoPor(),
                    a.getFechaResolucion(), a.getFechaRegistro());
        }
    }

    public record Asistencia(Long id, Long empleadoId, LocalDateTime entrada, LocalDateTime salida,
            OrigenAsistencia origen, String nota, String registradoPor) {
        public static Asistencia de(RhAsistencia a) {
            return new Asistencia(a.getId(), a.getEmpleadoId(), a.getEntrada(), a.getSalida(), a.getOrigen(),
                    a.getNota(), a.getRegistradoPor());
        }
    }

    public record Vacante(Long id, String titulo, Long areaTrabajoId, EstadoVacante estado, String descripcion,
            LocalDate fechaApertura, LocalDate fechaCierre) {
        public static Vacante de(RhVacante v) {
            return new Vacante(v.getId(), v.getTitulo(), v.getAreaTrabajoId(), v.getEstado(), v.getDescripcion(),
                    v.getFechaApertura(), v.getFechaCierre());
        }
    }

    public record Candidatura(Long id, Long vacanteId, String nombre, String email, String telefono,
            EtapaCandidatura etapa, String notas, LocalDateTime fechaRegistro) {
        public static Candidatura de(RhCandidatura c) {
            return new Candidatura(c.getId(), c.getVacanteId(), c.getNombre(), c.getEmail(), c.getTelefono(),
                    c.getEtapa(), c.getNotas(), c.getFechaRegistro());
        }
    }

    public record Evaluacion(Long id, Long empleadoId, LocalDate periodoDesde, LocalDate periodoHasta,
            EstadoEvaluacion estado, String objetivos, String comentarios, BigDecimal calificacion, String evaluador,
            LocalDateTime fechaRegistro) {
        public static Evaluacion de(RhEvaluacion e) {
            return new Evaluacion(e.getId(), e.getEmpleadoId(), e.getPeriodoDesde(), e.getPeriodoHasta(), e.getEstado(),
                    e.getObjetivos(), e.getComentarios(), e.getCalificacion(), e.getEvaluador(), e.getFechaRegistro());
        }
    }

    /** Respuesta de /rh/me: todo lo que la persona puede ver de sí misma. */
    public record MiRh(Long empleadoId, String nombre, DatosLaborales expediente, List<Contrato> contratos,
            List<Saldo> saldos, List<Ausencia> ausencias, List<Asistencia> asistencias, List<Evaluacion> evaluaciones) {}
}
