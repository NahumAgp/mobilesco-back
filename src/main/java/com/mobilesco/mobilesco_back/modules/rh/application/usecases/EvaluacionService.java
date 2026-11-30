package com.mobilesco.mobilesco_back.modules.rh.application.usecases;

import static com.mobilesco.mobilesco_back.modules.rh.application.usecases.RhTexto.limpio;

import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.mobilesco.mobilesco_back.modules.empleado.application.usecases.EmpleadoConsultaService;
import com.mobilesco.mobilesco_back.modules.rh.domain.enums.EstadoEvaluacion;
import com.mobilesco.mobilesco_back.modules.rh.domain.models.RhEvaluacion;
import com.mobilesco.mobilesco_back.modules.rh.infrastructure.in.api.dtos.RhRequests;
import com.mobilesco.mobilesco_back.modules.rh.infrastructure.out.persistence.repositories.RhEvaluacionRepository;
import com.mobilesco.mobilesco_back.modules.shared.application.exceptions.ResourceNotFoundException;
import com.mobilesco.mobilesco_back.modules.shared.application.exceptions.ValidationException;

import lombok.RequiredArgsConstructor;

/** Evaluaciones de desempeño: BORRADOR (editable) → FINALIZADA (visible para la persona). */
@Service
@RequiredArgsConstructor
@Transactional
public class EvaluacionService {
    private final EmpleadoConsultaService empleados;
    private final RhEvaluacionRepository evaluaciones;

    @Transactional(readOnly = true)
    public List<RhEvaluacion> evaluaciones(Long empleadoId) {
        empleados.obtener(empleadoId);
        return evaluaciones.findByEmpleadoIdOrderByPeriodoDesdeDesc(empleadoId);
    }

    @Transactional(readOnly = true)
    public List<RhEvaluacion> finalizadas(Long empleadoId) {
        return evaluaciones.findByEmpleadoIdAndEstadoOrderByPeriodoDesdeDesc(empleadoId, EstadoEvaluacion.FINALIZADA);
    }

    public RhEvaluacion crear(RhRequests.Evaluacion dto, String actor) {
        empleados.obtener(dto.empleadoId());
        RhEvaluacion e = new RhEvaluacion();
        e.setEmpleadoId(dto.empleadoId());
        e.setEstado(EstadoEvaluacion.BORRADOR);
        e.setEvaluador(actor);
        aplicar(e, dto);
        return evaluaciones.save(e);
    }

    public RhEvaluacion actualizar(Long id, RhRequests.Evaluacion dto) {
        RhEvaluacion e = buscar(id);
        if (e.getEstado() != EstadoEvaluacion.BORRADOR) throw new ValidationException("La evaluación ya está finalizada");
        if (!e.getEmpleadoId().equals(dto.empleadoId())) throw new ValidationException("No se puede reasignar la evaluación");
        aplicar(e, dto);
        return evaluaciones.save(e);
    }

    public RhEvaluacion finalizar(Long id) {
        RhEvaluacion e = buscar(id);
        if (e.getEstado() != EstadoEvaluacion.BORRADOR) throw new ValidationException("La evaluación ya está finalizada");
        if (e.getCalificacion() == null) throw new ValidationException("Captura la calificación antes de finalizar");
        e.setEstado(EstadoEvaluacion.FINALIZADA);
        return evaluaciones.save(e);
    }

    private RhEvaluacion buscar(Long id) {
        return evaluaciones.findById(id).orElseThrow(() -> new ResourceNotFoundException("Evaluación no encontrada"));
    }

    private void aplicar(RhEvaluacion e, RhRequests.Evaluacion dto) {
        if (dto.periodoHasta().isBefore(dto.periodoDesde())) throw new ValidationException("Periodo inválido");
        e.setPeriodoDesde(dto.periodoDesde());
        e.setPeriodoHasta(dto.periodoHasta());
        e.setObjetivos(limpio(dto.objetivos()));
        e.setComentarios(limpio(dto.comentarios()));
        e.setCalificacion(dto.calificacion());
    }
}
