package com.mobilesco.mobilesco_back.modules.cfdi.infrastructure.out.persistence.repositories;

import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.mobilesco.mobilesco_back.modules.cfdi.domain.models.InsumoProveedorEquivalenciaModel;

import jakarta.persistence.LockModeType;

public interface InsumoProveedorEquivalenciaRepository extends JpaRepository<InsumoProveedorEquivalenciaModel, Long> {

    @EntityGraph(attributePaths = {"insumo", "insumo.unidadMedida", "unidadCompra"})
    Optional<InsumoProveedorEquivalenciaModel> findByClaveActiva(String claveActiva);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT e FROM InsumoProveedorEquivalenciaModel e WHERE e.claveActiva = :claveActiva")
    Optional<InsumoProveedorEquivalenciaModel> findByClaveActivaForUpdate(@Param("claveActiva") String claveActiva);

    @EntityGraph(attributePaths = {"proveedor", "insumo", "unidadCompra"})
    @Query("""
            SELECT e FROM InsumoProveedorEquivalenciaModel e
            WHERE (:proveedorId IS NULL OR e.proveedor.id = :proveedorId)
              AND (:insumoId IS NULL OR e.insumo.id = :insumoId)
              AND (:estado IS NULL OR e.estado = :estado)
              AND (:busqueda IS NULL
                   OR LOWER(COALESCE(e.codigoExterno, '')) LIKE LOWER(CONCAT('%', :busqueda, '%'))
                   OR LOWER(COALESCE(e.descripcionExterna, '')) LIKE LOWER(CONCAT('%', :busqueda, '%'))
                   OR LOWER(e.insumo.nombre) LIKE LOWER(CONCAT('%', :busqueda, '%'))
                   OR LOWER(e.insumo.codigo) LIKE LOWER(CONCAT('%', :busqueda, '%')))
            """)
    Page<InsumoProveedorEquivalenciaModel> buscar(
            @Param("proveedorId") Long proveedorId,
            @Param("insumoId") Long insumoId,
            @Param("estado") String estado,
            @Param("busqueda") String busqueda,
            Pageable pageable);
}
