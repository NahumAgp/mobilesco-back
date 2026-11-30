package com.mobilesco.mobilesco_back.modules.cfdi.infrastructure.out.persistence.repositories;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.mobilesco.mobilesco_back.modules.cfdi.domain.models.FacturaCfdiEventoModel;

public interface FacturaCfdiEventoRepository extends JpaRepository<FacturaCfdiEventoModel, Long> {

    List<FacturaCfdiEventoModel> findByFacturaIdOrderByFechaAscIdAsc(Long facturaId);
}
