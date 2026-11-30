package com.mobilesco.mobilesco_back.modules.rh.infrastructure.out.persistence.repositories;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import com.mobilesco.mobilesco_back.modules.rh.domain.models.RhCandidatura;

public interface RhCandidaturaRepository extends JpaRepository<RhCandidatura, Long> {
    List<RhCandidatura> findByVacanteIdOrderByFechaRegistroDesc(Long vacanteId);
}
