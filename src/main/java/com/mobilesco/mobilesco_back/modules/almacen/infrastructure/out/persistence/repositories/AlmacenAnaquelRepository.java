package com.mobilesco.mobilesco_back.modules.almacen.infrastructure.out.persistence.repositories;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.mobilesco.mobilesco_back.modules.almacen.domain.models.AlmacenAnaquelModel;

public interface AlmacenAnaquelRepository extends JpaRepository<AlmacenAnaquelModel, Long> {

    List<AlmacenAnaquelModel> findByAlmacenIdOrderByPosicionAsc(Long almacenId);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("DELETE FROM AlmacenAnaquelModel a WHERE a.almacenId = :almacenId")
    void borrarDelAlmacen(@Param("almacenId") Long almacenId);
}
