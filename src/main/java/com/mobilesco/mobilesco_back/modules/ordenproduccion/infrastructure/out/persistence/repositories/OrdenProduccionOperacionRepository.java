package com.mobilesco.mobilesco_back.modules.ordenproduccion.infrastructure.out.persistence.repositories;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import jakarta.persistence.LockModeType;
import org.springframework.data.repository.query.Param;
import com.mobilesco.mobilesco_back.modules.ordenproduccion.domain.models.OrdenProduccionOperacionModel;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import com.mobilesco.mobilesco_back.modules.ordenproduccion.domain.models.EstadoOrdenProduccion;
public interface OrdenProduccionOperacionRepository extends JpaRepository<OrdenProduccionOperacionModel,Long> {
    @Query("""
        select x from OrdenProduccionOperacionModel x
        join fetch x.detalle d join fetch d.orden o
        where o.estado in :estados and (:todas=true or exists (
            select 1 from OrdenProduccionOperacionModel y where y.detalle=d and y.areaTrabajo.id in :areaIds))
        order by o.fechaCompromiso asc, o.id asc, d.id asc, x.secuencia asc, x.id asc
        """)
    List<OrdenProduccionOperacionModel> findTrabajoActivo(@Param("todas") boolean todas, @Param("areaIds") Collection<Long> areaIds,
            @Param("estados") Set<EstadoOrdenProduccion> estados);

    @Query("select distinct x.detalle.orden.id from OrdenProduccionOperacionModel x where x.id in :ids order by x.detalle.orden.id")
    List<Long> findOrdenIds(@Param("ids") Collection<Long> ids);

    /** Con bloqueo se leen las cantidades vigentes aunque otra área acabe de registrar. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
        select x from OrdenProduccionOperacionModel x
        where x.detalle.id in (select d.id from OrdenProduccionDetalleModel d where d.orden.id=:ordenId)
        order by x.detalle.id, x.secuencia, x.id
        """)
    List<OrdenProduccionOperacionModel> findByOrdenForUpdate(@Param("ordenId") Long ordenId);
}
