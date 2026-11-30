package com.mobilesco.mobilesco_back.modules.rh.infrastructure.out.persistence.repositories;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import com.mobilesco.mobilesco_back.modules.rh.domain.enums.EstadoEvaluacion;
import com.mobilesco.mobilesco_back.modules.rh.domain.models.RhEvaluacion;

public interface RhEvaluacionRepository extends JpaRepository<RhEvaluacion, Long> {
    List<RhEvaluacion> findByEmpleadoIdOrderByPeriodoDesdeDesc(Long empleadoId);

    List<RhEvaluacion> findByEmpleadoIdAndEstadoOrderByPeriodoDesdeDesc(Long empleadoId, EstadoEvaluacion estado);

    long countByEstado(EstadoEvaluacion estado);
}
