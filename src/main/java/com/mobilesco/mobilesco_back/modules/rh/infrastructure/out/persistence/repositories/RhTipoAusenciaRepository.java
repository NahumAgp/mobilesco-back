package com.mobilesco.mobilesco_back.modules.rh.infrastructure.out.persistence.repositories;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import com.mobilesco.mobilesco_back.modules.rh.domain.models.RhTipoAusencia;

public interface RhTipoAusenciaRepository extends JpaRepository<RhTipoAusencia, Long> {
    boolean existsByCodigoIgnoreCase(String codigo);

    List<RhTipoAusencia> findByActivoTrueOrderByIdAsc();

    List<RhTipoAusencia> findAllByOrderByIdAsc();
}
