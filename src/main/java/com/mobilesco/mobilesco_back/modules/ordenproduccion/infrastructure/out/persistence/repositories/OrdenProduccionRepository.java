package com.mobilesco.mobilesco_back.modules.ordenproduccion.infrastructure.out.persistence.repositories;

import org.springframework.data.domain.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import com.mobilesco.mobilesco_back.modules.ordenproduccion.domain.models.*;
import java.time.LocalDate;
import java.util.Optional;

public interface OrdenProduccionRepository extends JpaRepository<OrdenProduccionModel,Long> {
    @Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @Query("select o from OrdenProduccionModel o where o.id = :id")
    Optional<OrdenProduccionModel> findByIdForUpdate(@Param("id") Long id);
    boolean existsByCotizacionId(Long cotizacionId);
    boolean existsByPedidoVentaIdAndEstadoNot(Long pedidoVentaId, EstadoOrdenProduccion estado);
    Optional<OrdenProduccionModel> findFirstByPedidoVentaIdAndEstadoNotOrderByIdDesc(
        Long pedidoVentaId, EstadoOrdenProduccion estado);
    @Query("""
        select distinct o from OrdenProduccionModel o left join o.detalles d left join o.cliente c
        where (:estado is null or o.estado=:estado) and (:origen is null or o.origen=:origen)
        and (:desde is null or o.fechaInicioProgramada>=:desde) and (:hasta is null or o.fechaInicioProgramada<=:hasta)
        and (:texto is null or lower(o.folio) like lower(concat('%',:texto,'%'))
             or lower(d.nombreSnapshot) like lower(concat('%',:texto,'%'))
             or lower(d.skuSnapshot) like lower(concat('%',:texto,'%'))
             or lower(coalesce(c.nombre,'')) like lower(concat('%',:texto,'%')))
        """)
    Page<OrdenProduccionModel> buscar(@Param("estado") EstadoOrdenProduccion estado, @Param("origen") OrigenOrdenProduccion origen,
        @Param("texto") String texto, @Param("desde") LocalDate desde, @Param("hasta") LocalDate hasta, Pageable pageable);
}
