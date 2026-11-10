package com.mobilesco.mobilesco_back.modules.compra.infrastructure.out.persistence.repositories;

import java.time.LocalDateTime;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.mobilesco.mobilesco_back.modules.compra.domain.models.ComprobanteCompraModel;

import jakarta.persistence.LockModeType;

public interface ComprobanteCompraRepository extends JpaRepository<ComprobanteCompraModel, String> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from ComprobanteCompraModel c where c.id = :id")
    Optional<ComprobanteCompraModel> findByIdForUpdate(@Param("id") String id);

    Optional<ComprobanteCompraModel> findByCompraId(Long compraId);

    @Modifying
    @Query("delete from ComprobanteCompraModel c where c.compraId is null and c.fechaCarga < :fecha")
    int deleteByCompraIdIsNullAndFechaCargaBefore(@Param("fecha") LocalDateTime fecha);
}
