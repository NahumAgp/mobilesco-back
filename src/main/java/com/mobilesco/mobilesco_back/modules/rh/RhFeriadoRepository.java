package com.mobilesco.mobilesco_back.modules.rh;
import java.time.LocalDate;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
public interface RhFeriadoRepository extends JpaRepository<RhFeriado,Long> {
    List<RhFeriado> findByFechaBetween(LocalDate desde,LocalDate hasta);
}
