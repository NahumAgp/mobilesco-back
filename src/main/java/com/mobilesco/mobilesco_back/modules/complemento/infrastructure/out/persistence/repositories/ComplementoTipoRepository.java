package com.mobilesco.mobilesco_back.modules.complemento.infrastructure.out.persistence.repositories;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.mobilesco.mobilesco_back.modules.complemento.domain.models.ComplementoTipoModel;

@Repository
public interface ComplementoTipoRepository extends JpaRepository<ComplementoTipoModel, Long> {
    Optional<ComplementoTipoModel> findByCodigoIgnoreCase(String codigo);
    Optional<ComplementoTipoModel> findByNombreIgnoreCase(String nombre);
    List<ComplementoTipoModel> findAllByOrderByOrdenAscIdAsc();
}
