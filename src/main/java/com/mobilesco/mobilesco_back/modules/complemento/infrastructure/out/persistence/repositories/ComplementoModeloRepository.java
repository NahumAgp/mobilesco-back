package com.mobilesco.mobilesco_back.modules.complemento.infrastructure.out.persistence.repositories;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.mobilesco.mobilesco_back.modules.complemento.domain.models.ComplementoModeloModel;

@Repository
public interface ComplementoModeloRepository extends JpaRepository<ComplementoModeloModel, Long> {
    Optional<ComplementoModeloModel> findByCodigoIgnoreCase(String codigo);
    Optional<ComplementoModeloModel> findByTipoIdAndNombreIgnoreCase(Long tipoId, String nombre);
    List<ComplementoModeloModel> findAllByOrderByTipoOrdenAscNombreAsc();
    List<ComplementoModeloModel> findByActivoTrueAndTipoActivoTrueOrderByTipoOrdenAscNombreAsc();
    long countByTipoId(Long tipoId);
}
