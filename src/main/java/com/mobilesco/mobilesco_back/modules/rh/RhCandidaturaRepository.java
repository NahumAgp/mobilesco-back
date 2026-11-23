package com.mobilesco.mobilesco_back.modules.rh;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
public interface RhCandidaturaRepository extends JpaRepository<RhCandidatura,Long> {
    List<RhCandidatura> findByVacanteIdOrderByFechaRegistroDesc(Long vacanteId);
}
