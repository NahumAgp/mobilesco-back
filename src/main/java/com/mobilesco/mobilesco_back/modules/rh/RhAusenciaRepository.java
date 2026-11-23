package com.mobilesco.mobilesco_back.modules.rh;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
public interface RhAusenciaRepository extends JpaRepository<RhAusencia,Long> {
    List<RhAusencia> findByEmpleadoIdOrderByFechaRegistroDesc(Long empleadoId);
    List<RhAusencia> findByEstadoOrderByFechaRegistroDesc(String estado);
}
