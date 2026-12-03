package com.mobilesco.mobilesco_back.modules.pedidoventa.infrastructure.out.persistence.repositories;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import com.mobilesco.mobilesco_back.modules.pedidoventa.domain.models.*;
import jakarta.persistence.LockModeType;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface PedidoVentaRepository extends JpaRepository<PedidoVentaModel, Long> {
    boolean existsByCotizacionId(Long cotizacionId);

    @Query("select p.id from PedidoVentaModel p where p.estado in :estados")
    List<Long> buscarIdsPorEstados(@Param("estados") Collection<EstadoPedidoVenta> estados);

    interface CierresVendedor { String getUsuario(); long getVentas(); BigDecimal getMonto(); }

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from PedidoVentaModel p where p.id = :id")
    Optional<PedidoVentaModel> findByIdForUpdate(@Param("id") Long id);

    @Query("""
        select p.creadoPor as usuario, count(p) as ventas, sum(p.total) as monto from PedidoVentaModel p
        where p.estado <> com.mobilesco.mobilesco_back.modules.pedidoventa.domain.models.EstadoPedidoVenta.CANCELADO and p.fechaPedido between :desde and :hasta
        group by p.creadoPor order by sum(p.total) desc
        """)
    List<CierresVendedor> sumarPorVendedor(@Param("desde") LocalDate desde, @Param("hasta") LocalDate hasta);

    /** Con limite sólo cuenta las ventas cuya fecha límite de pago ya pasó. */
    @Query("""
        select coalesce(sum(p.total), 0) from PedidoVentaModel p
        where p.estado <> com.mobilesco.mobilesco_back.modules.pedidoventa.domain.models.EstadoPedidoVenta.CANCELADO and (:limite is null or p.fechaLimitePago < :limite)
        """)
    BigDecimal sumarVigentes(@Param("limite") LocalDate limite);

    /** cobro: PENDIENTE (con saldo), VENCIDA (con saldo y fecha límite pasada) o PAGADA. */
    @Query("""
        select distinct p from PedidoVentaModel p left join p.detalles d left join p.cliente c
        where (:estado is null or p.estado = :estado)
          and (:desde is null or p.fechaPedido >= :desde)
          and (:hasta is null or p.fechaPedido <= :hasta)
          and (:texto is null or lower(p.folio) like lower(concat('%', :texto, '%'))
               or lower(coalesce(c.nombre, '')) like lower(concat('%', :texto, '%'))
               or lower(coalesce(c.nombreComercial, '')) like lower(concat('%', :texto, '%'))
               or lower(coalesce(c.razonSocial, '')) like lower(concat('%', :texto, '%'))
               or lower(d.skuSnapshot) like lower(concat('%', :texto, '%'))
               or lower(d.nombreSnapshot) like lower(concat('%', :texto, '%')))
          and (:cobro is null or (p.estado <> com.mobilesco.mobilesco_back.modules.pedidoventa.domain.models.EstadoPedidoVenta.CANCELADO
               and ((:cobro = 'PAGADA' and p.total <=
                        (select coalesce(sum(x.monto), 0) from PagoVentaModel x where x.pedido = p and x.fechaAnulacion is null))
                 or ((:cobro = 'PENDIENTE' or (:cobro = 'VENCIDA' and p.fechaLimitePago < :hoy)) and p.total >
                        (select coalesce(sum(y.monto), 0) from PagoVentaModel y where y.pedido = p and y.fechaAnulacion is null)))))
        """)
    Page<PedidoVentaModel> buscar(@Param("estado") EstadoPedidoVenta estado, @Param("texto") String texto,
            @Param("desde") LocalDate desde, @Param("hasta") LocalDate hasta,
            @Param("cobro") String cobro, @Param("hoy") LocalDate hoy, Pageable pageable);
}
