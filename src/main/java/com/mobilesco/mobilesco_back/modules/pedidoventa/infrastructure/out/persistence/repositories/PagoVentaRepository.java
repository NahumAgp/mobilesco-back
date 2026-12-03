package com.mobilesco.mobilesco_back.modules.pedidoventa.infrastructure.out.persistence.repositories;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.mobilesco.mobilesco_back.modules.pedidoventa.domain.models.PagoVentaModel;

public interface PagoVentaRepository extends JpaRepository<PagoVentaModel, Long> {
    interface Cobrado { Long getPedidoId(); BigDecimal getMonto(); }

    Optional<PagoVentaModel> findBySolicitudId(String solicitudId);

    List<PagoVentaModel> findByPedidoIdOrderByFechaRegistroDesc(Long pedidoId);

    @Query("""
        select p.pedido.id as pedidoId, sum(p.monto) as monto from PagoVentaModel p
        where p.pedido.id in :pedidos and p.fechaAnulacion is null group by p.pedido.id
        """)
    List<Cobrado> sumarPorPedido(@Param("pedidos") Collection<Long> pedidos);

    @Query("select coalesce(sum(p.monto), 0) from PagoVentaModel p where p.fechaAnulacion is null and p.fechaPago between :desde and :hasta")
    BigDecimal sumarPeriodo(@Param("desde") LocalDate desde, @Param("hasta") LocalDate hasta);

    /** Con limite sólo cuenta los pagos de ventas cuya fecha límite ya pasó. */
    @Query("""
        select coalesce(sum(p.monto), 0) from PagoVentaModel p
        where p.fechaAnulacion is null
          and p.pedido.estado <> com.mobilesco.mobilesco_back.modules.pedidoventa.domain.models.EstadoPedidoVenta.CANCELADO
          and (:limite is null or p.pedido.fechaLimitePago < :limite)
        """)
    BigDecimal sumarVigentes(@Param("limite") LocalDate limite);
}
