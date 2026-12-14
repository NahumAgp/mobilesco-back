package com.mobilesco.mobilesco_back.modules.pedidoventa.infrastructure.out.persistence.repositories;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.mobilesco.mobilesco_back.modules.pedidoventa.domain.models.FolioHojaVentaModel;
import com.mobilesco.mobilesco_back.modules.pedidoventa.domain.models.TipoHojaVenta;

public interface FolioHojaVentaRepository extends JpaRepository<FolioHojaVentaModel, Long> {
    List<FolioHojaVentaModel> findByPedidoIdOrderByFechaRegistroDesc(Long pedidoId);

    Optional<FolioHojaVentaModel> findByTipoAndFolio(TipoHojaVenta tipo, String folio);

    @Query("select f.folio from FolioHojaVentaModel f where f.tipo = :tipo")
    List<String> folios(@Param("tipo") TipoHojaVenta tipo);
}
