package com.mobilesco.mobilesco_back.modules.productoterminado.infrastructure.out.persistence.repositories;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import com.mobilesco.mobilesco_back.modules.ordenproduccion.domain.models.OrdenProduccionDetalleModel;
import com.mobilesco.mobilesco_back.modules.pedidoventa.domain.models.PedidoVentaDetalleModel;
import com.mobilesco.mobilesco_back.modules.productoterminado.domain.models.InventarioProductoTerminadoModel;
import jakarta.persistence.LockModeType;

public interface InventarioProductoTerminadoRepository extends JpaRepository<InventarioProductoTerminadoModel, Long> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select i from InventarioProductoTerminadoModel i where i.producto.id = :productoId and i.color = :color")
    Optional<InventarioProductoTerminadoModel> findForUpdate(@Param("productoId") Long productoId, @Param("color") String color);

    /** Existencias con piezas sin dueño. */
    @Query("select i from InventarioProductoTerminadoModel i where i.existencia > i.reservado")
    List<InventarioProductoTerminadoModel> conLibres();

    /** Partidas de venta con piezas terminadas apartadas y aún sin entregar. */
    @Query("""
        select d from PedidoVentaDetalleModel d join fetch d.pedido p left join fetch p.cliente join fetch d.producto
        where d.cantidadReservada > 0
          and p.estado <> com.mobilesco.mobilesco_back.modules.pedidoventa.domain.models.EstadoPedidoVenta.CANCELADO
        """)
    List<PedidoVentaDetalleModel> partidasConDueno();

    @Query("""
        select od from OrdenProduccionDetalleModel od join fetch od.orden o
        where od.pedidoVentaDetalle.id in :detalleIds
          and o.estado <> com.mobilesco.mobilesco_back.modules.ordenproduccion.domain.models.EstadoOrdenProduccion.CANCELADA
        """)
    List<OrdenProduccionDetalleModel> partidasDeOrden(@Param("detalleIds") Collection<Long> detalleIds);
}
