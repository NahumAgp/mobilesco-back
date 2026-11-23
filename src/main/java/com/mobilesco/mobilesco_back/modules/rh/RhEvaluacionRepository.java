package com.mobilesco.mobilesco_back.modules.rh;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
public interface RhEvaluacionRepository extends JpaRepository<RhEvaluacion,Long> {
    List<RhEvaluacion> findByEmpleadoIdOrderByPeriodoDesdeDesc(Long empleadoId);
}
