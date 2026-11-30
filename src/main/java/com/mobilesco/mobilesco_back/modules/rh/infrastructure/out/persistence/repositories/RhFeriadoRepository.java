package com.mobilesco.mobilesco_back.modules.rh.infrastructure.out.persistence.repositories;

import java.time.LocalDate;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import com.mobilesco.mobilesco_back.modules.rh.domain.models.RhFeriado;

public interface RhFeriadoRepository extends JpaRepository<RhFeriado, Long> {
    List<RhFeriado> findByFechaBetween(LocalDate desde, LocalDate hasta);

    List<RhFeriado> findAllByOrderByFechaAsc();

    boolean existsByFecha(LocalDate fecha);
}
