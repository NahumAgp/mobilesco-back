package com.mobilesco.mobilesco_back.modules.ordenproduccion.infrastructure.out.persistence.repositories;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import com.mobilesco.mobilesco_back.modules.ordenproduccion.domain.models.OrdenProduccionAvanceOperacionModel;

public interface OrdenProduccionAvanceOperacionRepository extends JpaRepository<OrdenProduccionAvanceOperacionModel,Long> {
    Optional<OrdenProduccionAvanceOperacionModel> findBySolicitudId(String solicitudId);

    @Query("""
        select a from OrdenProduccionAvanceOperacionModel a
        join fetch a.operacionOrden x join fetch x.detalle d join fetch d.orden
        where :areaId is null or x.areaTrabajo.id=:areaId
        order by a.fechaRegistro desc, a.id desc
        """)
    List<OrdenProduccionAvanceOperacionModel> findRecientes(@Param("areaId") Long areaId, Pageable pageable);

    @Query("""
        select coalesce(sum(a.cantidad),0) from OrdenProduccionAvanceOperacionModel a
        where a.fechaRegistro>=:desde and (:areaId is null or a.operacionOrden.areaTrabajo.id=:areaId)
        """)
    BigDecimal sumarDesde(@Param("areaId") Long areaId, @Param("desde") LocalDateTime desde);
}
