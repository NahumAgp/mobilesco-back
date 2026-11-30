package com.mobilesco.mobilesco_back.modules.cfdi.infrastructure.out.persistence.repositories;

import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.mobilesco.mobilesco_back.modules.cfdi.domain.models.FacturaCfdiModel;

import jakarta.persistence.LockModeType;

public interface FacturaCfdiRepository extends JpaRepository<FacturaCfdiModel, Long> {

    Optional<FacturaCfdiModel> findByUuid(String uuid);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT f FROM FacturaCfdiModel f WHERE f.id = :id")
    Optional<FacturaCfdiModel> findByIdForUpdate(@Param("id") Long id);

    @EntityGraph(attributePaths = {"proveedor", "compra"})
    @Query("""
            SELECT f FROM FacturaCfdiModel f
            WHERE (:estado IS NULL OR f.estado = :estado)
              AND (:estadoSat IS NULL OR f.estadoSat = :estadoSat)
              AND (:busqueda IS NULL
                   OR LOWER(f.uuid) LIKE LOWER(CONCAT('%', :busqueda, '%'))
                   OR LOWER(COALESCE(f.serie, '')) LIKE LOWER(CONCAT('%', :busqueda, '%'))
                   OR LOWER(COALESCE(f.folio, '')) LIKE LOWER(CONCAT('%', :busqueda, '%'))
                   OR LOWER(f.emisorRfc) LIKE LOWER(CONCAT('%', :busqueda, '%'))
                   OR LOWER(COALESCE(f.emisorNombre, '')) LIKE LOWER(CONCAT('%', :busqueda, '%')))
            """)
    Page<FacturaCfdiModel> buscar(
            @Param("busqueda") String busqueda,
            @Param("estado") String estado,
            @Param("estadoSat") String estadoSat,
            Pageable pageable);

    @Query("SELECT f FROM FacturaCfdiModel f WHERE f.compra.id = :compraId ORDER BY f.fechaEmision ASC")
    List<FacturaCfdiModel> findByCompraId(@Param("compraId") Long compraId);
}
