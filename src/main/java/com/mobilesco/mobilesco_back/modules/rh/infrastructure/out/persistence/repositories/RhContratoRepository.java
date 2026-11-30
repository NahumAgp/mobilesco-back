package com.mobilesco.mobilesco_back.modules.rh.infrastructure.out.persistence.repositories;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import com.mobilesco.mobilesco_back.modules.rh.domain.enums.EstadoContrato;
import com.mobilesco.mobilesco_back.modules.rh.domain.models.RhContrato;

public interface RhContratoRepository extends JpaRepository<RhContrato, Long> {
    List<RhContrato> findByEmpleadoIdOrderByFechaInicioDesc(Long empleadoId);

    /** Contrato en los estados indicados que se cruza con [inicio, fin]; un fin nulo se considera indefinido. */
    @Query("""
        select case when count(c) > 0 then true else false end from RhContrato c
        where c.empleadoId = :empleadoId and c.estado in :estados
          and c.fechaInicio <= :fin and (c.fechaFin is null or c.fechaFin >= :inicio)
        """)
    boolean existeTraslape(@Param("empleadoId") Long empleadoId, @Param("estados") Collection<EstadoContrato> estados,
            @Param("inicio") LocalDate inicio, @Param("fin") LocalDate fin);
}
