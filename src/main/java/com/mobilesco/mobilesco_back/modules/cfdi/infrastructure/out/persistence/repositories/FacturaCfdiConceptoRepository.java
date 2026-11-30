package com.mobilesco.mobilesco_back.modules.cfdi.infrastructure.out.persistence.repositories;

import java.util.List;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.mobilesco.mobilesco_back.modules.cfdi.domain.models.FacturaCfdiConceptoModel;

public interface FacturaCfdiConceptoRepository extends JpaRepository<FacturaCfdiConceptoModel, Long> {

    @EntityGraph(attributePaths = {"insumo", "insumo.unidadMedida", "unidadCompra", "equivalencia", "detalleCompra"})
    @Query("SELECT c FROM FacturaCfdiConceptoModel c WHERE c.factura.id = :facturaId ORDER BY c.numeroLinea ASC")
    List<FacturaCfdiConceptoModel> findByFacturaId(@Param("facturaId") Long facturaId);
}
