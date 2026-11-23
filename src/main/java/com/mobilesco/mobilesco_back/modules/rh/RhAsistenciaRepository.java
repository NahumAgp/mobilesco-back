package com.mobilesco.mobilesco_back.modules.rh;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
public interface RhAsistenciaRepository extends JpaRepository<RhAsistencia,Long> {
    Optional<RhAsistencia> findFirstByEmpleadoIdAndSalidaIsNullOrderByEntradaDesc(Long empleadoId);
    List<RhAsistencia> findByEmpleadoIdOrderByEntradaDesc(Long empleadoId);
}
