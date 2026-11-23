package com.mobilesco.mobilesco_back.modules.ordenproduccion.infrastructure.out.persistence.repositories;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import com.mobilesco.mobilesco_back.modules.ordenproduccion.domain.models.OrdenProduccionAvanceOperacionModel;

public interface OrdenProduccionAvanceOperacionRepository extends JpaRepository<OrdenProduccionAvanceOperacionModel,Long> {
    Optional<OrdenProduccionAvanceOperacionModel> findBySolicitudId(String solicitudId);
}
