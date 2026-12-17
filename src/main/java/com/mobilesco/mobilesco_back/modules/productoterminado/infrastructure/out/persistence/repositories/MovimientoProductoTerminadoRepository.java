package com.mobilesco.mobilesco_back.modules.productoterminado.infrastructure.out.persistence.repositories;

import java.time.LocalDateTime;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import com.mobilesco.mobilesco_back.modules.productoterminado.domain.models.*;

public interface MovimientoProductoTerminadoRepository extends JpaRepository<MovimientoProductoTerminadoModel, Long> {
    boolean existsByTipoAndReferenciaId(TipoMovimientoProductoTerminado tipo, Long referenciaId);
    List<MovimientoProductoTerminadoModel> findByPedidoVentaIdAndTipoOrderByFechaRegistroDesc(Long pedidoId, TipoMovimientoProductoTerminado tipo);

    /** Última entrada de cada existencia y pedido: desde cuándo espera el producto. Columnas: inventario, pedido, fecha. */
    @Query("""
        select m.inventario.id, m.pedidoVenta.id, max(m.fechaRegistro) from MovimientoProductoTerminadoModel m
        where m.pedidoVenta is not null
          and m.tipo = com.mobilesco.mobilesco_back.modules.productoterminado.domain.models.TipoMovimientoProductoTerminado.ENTRADA_PRODUCCION
        group by m.inventario.id, m.pedidoVenta.id
        """)
    List<Object[]> ultimasEntradasPorPedido();

    /** Último movimiento de cada existencia. Columnas: inventario, fecha. */
    @Query("select m.inventario.id, max(m.fechaRegistro) from MovimientoProductoTerminadoModel m group by m.inventario.id")
    List<Object[]> ultimosMovimientos();

    List<MovimientoProductoTerminadoModel> findTop50ByInventarioProductoIdAndInventarioColorOrderByFechaRegistroDesc(Long productoId, String color);
}
