package com.mobilesco.mobilesco_back.modules.rh.infrastructure.out.persistence.repositories;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import com.mobilesco.mobilesco_back.modules.rh.domain.models.RhAsistencia;

public interface RhAsistenciaRepository extends JpaRepository<RhAsistencia, Long> {
    Optional<RhAsistencia> findFirstByEmpleadoIdAndSalidaIsNullOrderByEntradaDesc(Long empleadoId);

    Page<RhAsistencia> findByEmpleadoIdOrderByEntradaDesc(Long empleadoId, Pageable pageable);

    List<RhAsistencia> findByEmpleadoIdAndEntradaGreaterThanEqualOrderByEntradaDesc(Long empleadoId, LocalDateTime desde);

    /** Otro registro del mismo empleado que se cruza con [entrada, salida); uno sin salida cuenta como abierto. */
    @Query("""
        select case when count(a) > 0 then true else false end from RhAsistencia a
        where a.empleadoId = :empleadoId and a.id <> :excluirId
          and a.entrada < :salida and (a.salida is null or a.salida > :entrada)
        """)
    boolean existeTraslape(@Param("empleadoId") Long empleadoId, @Param("excluirId") Long excluirId,
            @Param("entrada") LocalDateTime entrada, @Param("salida") LocalDateTime salida);
}
