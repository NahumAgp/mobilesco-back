package com.mobilesco.mobilesco_back.modules.ordenproduccion.infrastructure.out.persistence.repositories;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Collection;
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
        left join fetch a.empleado
        where :todas=true or x.areaTrabajo.id in :areaIds
        order by a.fechaRegistro desc, a.id desc
        """)
    List<OrdenProduccionAvanceOperacionModel> findRecientes(@Param("todas") boolean todas, @Param("areaIds") Collection<Long> areaIds, Pageable pageable);

    @Query("""
        select coalesce(sum(a.cantidad),0) from OrdenProduccionAvanceOperacionModel a
        where a.fechaRegistro>=:desde and (:todas=true or a.operacionOrden.areaTrabajo.id in :areaIds)
        """)
    BigDecimal sumarDesde(@Param("todas") boolean todas, @Param("areaIds") Collection<Long> areaIds, @Param("desde") LocalDateTime desde);
}
