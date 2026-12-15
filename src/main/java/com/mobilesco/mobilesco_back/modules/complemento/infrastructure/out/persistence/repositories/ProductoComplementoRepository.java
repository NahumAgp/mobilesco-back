package com.mobilesco.mobilesco_back.modules.complemento.infrastructure.out.persistence.repositories;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.mobilesco.mobilesco_back.modules.complemento.domain.models.ProductoComplementoModel;

@Repository
public interface ProductoComplementoRepository extends JpaRepository<ProductoComplementoModel, Long> {
    long countByModeloId(Long complementoModeloId);
    long countByTipoId(Long tipoId);
}
