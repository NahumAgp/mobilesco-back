package com.mobilesco.mobilesco_back.modules.rh.infrastructure.out.persistence.repositories;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import com.mobilesco.mobilesco_back.modules.rh.domain.enums.EstadoAusencia;
import com.mobilesco.mobilesco_back.modules.rh.domain.models.RhAusencia;

public interface RhAusenciaRepository extends JpaRepository<RhAusencia, Long> {
    List<RhAusencia> findByEmpleadoIdOrderByFechaRegistroDesc(Long empleadoId);

    Page<RhAusencia> findByEmpleadoIdOrderByFechaRegistroDesc(Long empleadoId, Pageable pageable);

    List<RhAusencia> findByEstadoOrderByFechaRegistroDesc(EstadoAusencia estado);

    long countByEstado(EstadoAusencia estado);

    boolean existsByTipoId(Long tipoId);

    @Query("""
        select case when count(a) > 0 then true else false end from RhAusencia a
        where a.empleadoId = :empleadoId and a.estado in :estados
          and a.hasta >= :desde and a.desde <= :hasta
        """)
    boolean existeTraslape(@Param("empleadoId") Long empleadoId, @Param("estados") Collection<EstadoAusencia> estados,
            @Param("desde") LocalDate desde, @Param("hasta") LocalDate hasta);

    /** Días en el estado indicado de un tipo, para solicitudes cuyo inicio cae en [inicio, fin]. */
    @Query("""
        select coalesce(sum(a.dias), 0) from RhAusencia a
        where a.empleadoId = :empleadoId and a.tipoId = :tipoId and a.estado = :estado
          and a.desde between :inicio and :fin
        """)
    BigDecimal sumarDias(@Param("empleadoId") Long empleadoId, @Param("tipoId") Long tipoId,
            @Param("estado") EstadoAusencia estado, @Param("inicio") LocalDate inicio, @Param("fin") LocalDate fin);
}
