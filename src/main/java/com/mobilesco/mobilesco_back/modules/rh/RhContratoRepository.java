package com.mobilesco.mobilesco_back.modules.rh;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
public interface RhContratoRepository extends JpaRepository<RhContrato,Long> {
    List<RhContrato> findByEmpleadoIdOrderByFechaInicioDesc(Long empleadoId);
}
