package com.mobilesco.mobilesco_back.modules.rh.infrastructure.out.persistence.repositories;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import com.mobilesco.mobilesco_back.modules.rh.domain.enums.EstadoVacante;
import com.mobilesco.mobilesco_back.modules.rh.domain.models.RhVacante;

public interface RhVacanteRepository extends JpaRepository<RhVacante, Long> {
    List<RhVacante> findAllByOrderByIdAsc();

    long countByEstado(EstadoVacante estado);
}
