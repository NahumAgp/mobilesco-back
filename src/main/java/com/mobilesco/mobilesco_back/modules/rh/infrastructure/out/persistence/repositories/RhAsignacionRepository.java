package com.mobilesco.mobilesco_back.modules.rh.infrastructure.out.persistence.repositories;

import java.math.BigDecimal;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import com.mobilesco.mobilesco_back.modules.rh.domain.models.RhAsignacion;

public interface RhAsignacionRepository extends JpaRepository<RhAsignacion, Long> {
    List<RhAsignacion> findByEmpleadoIdOrderByFechaRegistroDesc(Long empleadoId);

    @Query("""
        select coalesce(sum(a.dias), 0) from RhAsignacion a
        where a.empleadoId = :empleadoId and a.tipoId = :tipoId and a.ejercicio = :ejercicio
        """)
    BigDecimal sumarDias(@Param("empleadoId") Long empleadoId, @Param("tipoId") Long tipoId,
            @Param("ejercicio") int ejercicio);
}
