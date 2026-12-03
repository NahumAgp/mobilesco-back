package com.mobilesco.mobilesco_back.modules.ordenproduccion.infrastructure.out.persistence.repositories;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import com.mobilesco.mobilesco_back.modules.ordenproduccion.domain.models.OrdenProduccionOperacionModel;
import java.util.List;
import java.util.Set;
import com.mobilesco.mobilesco_back.modules.ordenproduccion.domain.models.EstadoOrdenProduccion;
public interface OrdenProduccionOperacionRepository extends JpaRepository<OrdenProduccionOperacionModel,Long> {
    @Query("""
        select x from OrdenProduccionOperacionModel x
        join fetch x.detalle d join fetch d.orden o
        where x.areaTrabajo is not null and (:areaId is null or x.areaTrabajo.id=:areaId) and o.estado in :estados
        order by o.fechaCompromiso asc, o.id asc, x.secuencia asc
        """)
    List<OrdenProduccionOperacionModel> findTrabajoActivo(@Param("areaId") Long areaId,
            @Param("estados") Set<EstadoOrdenProduccion> estados);
}
