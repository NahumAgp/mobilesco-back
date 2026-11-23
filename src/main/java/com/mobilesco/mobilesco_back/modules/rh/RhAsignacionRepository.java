package com.mobilesco.mobilesco_back.modules.rh;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
public interface RhAsignacionRepository extends JpaRepository<RhAsignacion,Long> {
    List<RhAsignacion> findByEmpleadoIdOrderByFechaRegistroDesc(Long empleadoId);
}
