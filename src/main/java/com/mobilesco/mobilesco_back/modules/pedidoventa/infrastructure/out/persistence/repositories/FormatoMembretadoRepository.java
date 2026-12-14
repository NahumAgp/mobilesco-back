package com.mobilesco.mobilesco_back.modules.pedidoventa.infrastructure.out.persistence.repositories;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.mobilesco.mobilesco_back.modules.pedidoventa.domain.models.FormatoMembretadoModel;
import com.mobilesco.mobilesco_back.modules.pedidoventa.domain.models.TipoHojaVenta;

import jakarta.persistence.LockModeType;

public interface FormatoMembretadoRepository extends JpaRepository<FormatoMembretadoModel, TipoHojaVenta> {
    /** Bloquea el formato para que dos impresiones simultáneas no tomen el mismo folio. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select f from FormatoMembretadoModel f where f.tipo = :tipo")
    Optional<FormatoMembretadoModel> bloquear(@Param("tipo") TipoHojaVenta tipo);
}
