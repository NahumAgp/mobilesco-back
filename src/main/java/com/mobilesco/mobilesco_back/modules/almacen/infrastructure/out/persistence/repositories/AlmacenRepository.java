package com.mobilesco.mobilesco_back.modules.almacen.infrastructure.out.persistence.repositories;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.mobilesco.mobilesco_back.modules.almacen.domain.models.AlmacenModel;
import com.mobilesco.mobilesco_back.modules.almacen.infrastructure.in.api.dtos.InsumoUbicadoDTO;

import jakarta.persistence.LockModeType;

public interface AlmacenRepository extends JpaRepository<AlmacenModel, Long> {

    List<AlmacenModel> findAllByOrderByActivoDescNombreAsc();

    List<AlmacenModel> findByActivoTrueOrderByNombreAsc();

    Optional<AlmacenModel> findByNombreNormalizado(String nombreNormalizado);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT a FROM AlmacenModel a WHERE a.id = :id")
    Optional<AlmacenModel> bloquear(@Param("id") Long id);

    /** Insumos directos por almacen: [almacenId, total, activos, conStockBajo]. */
    @Query("""
            SELECT i.almacen.id,
                   COUNT(i),
                   SUM(CASE WHEN i.activo = true THEN 1 ELSE 0 END),
                   SUM(CASE WHEN i.activo = true AND i.stockMinimo IS NOT NULL
                             AND (i.stockActual - COALESCE(i.stockApartado, 0)) <= i.stockMinimo THEN 1 ELSE 0 END)
            FROM InsumoModel i
            WHERE i.conjunto = false AND i.almacen IS NOT NULL
            GROUP BY i.almacen.id
            """)
    List<Object[]> resumenInsumosPorAlmacen();

    @Query("""
            SELECT new com.mobilesco.mobilesco_back.modules.almacen.infrastructure.in.api.dtos.InsumoUbicadoDTO(
                   i.id, i.codigo, i.nombre, i.ubicacion, i.fila, i.columna,
                   i.stockActual - COALESCE(i.stockApartado, 0), i.stockMinimo, u.simbolo)
            FROM InsumoModel i JOIN i.unidadMedida u
            WHERE i.almacen.id = :almacenId AND i.conjunto = false AND i.activo = true
            ORDER BY i.nombre, i.id
            """)
    List<InsumoUbicadoDTO> insumosUbicados(@Param("almacenId") Long almacenId);
}
