package com.mobilesco.mobilesco_back.modules.proveedor.infrastructure.out.persistence.repositories;

import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.mobilesco.mobilesco_back.modules.proveedor.domain.models.ProveedorModel;

public interface ProveedorRepository extends JpaRepository<ProveedorModel, Long> {

    @Modifying
    @Query(value = """
            UPDATE proveedor
            SET tipo_insumo = :codigoNuevo
            WHERE LOWER(tipo_insumo) = LOWER(:codigoAnterior)
            """, nativeQuery = true)
    int actualizarCodigoTipoInsumo(
            @Param("codigoAnterior") String codigoAnterior,
            @Param("codigoNuevo") String codigoNuevo);

    List<ProveedorModel> findByActivo(Boolean activo);
    Page<ProveedorModel> findByActivo(Boolean activo, Pageable pageable);

    List<ProveedorModel> findByNombreContainingIgnoreCase(String nombre);
    Page<ProveedorModel> findByNombreContainingIgnoreCase(String nombre, Pageable pageable);


    List<ProveedorModel> findByActivoAndNombreContainingIgnoreCase(Boolean activo, String nombre);
    Page<ProveedorModel> findByActivoAndNombreContainingIgnoreCase(Boolean activo, String nombre, Pageable pageable);

    Optional<ProveedorModel> findByRazonSocialIgnoreCase(String razonSocial);
    Optional<ProveedorModel> findByRfcIgnoreCase(String rfc);

    List<ProveedorModel> findByTipoInsumo_CodigoIgnoreCase(String tipoInsumo);

    @Query("""
        SELECT p
        FROM ProveedorModel p
        LEFT JOIN p.tipoInsumo ti
        WHERE (:activo IS NULL OR p.activo = :activo)
          AND (:tipoInsumo IS NULL OR LOWER(COALESCE(ti.codigo, '')) = LOWER(:tipoInsumo))
          AND (
                :busqueda IS NULL OR :busqueda = '' OR
                LOWER(COALESCE(p.razonSocial, '')) LIKE LOWER(CONCAT('%', :busqueda, '%')) OR
                LOWER(COALESCE(p.rfc, '')) LIKE LOWER(CONCAT('%', :busqueda, '%')) OR
                LOWER(
                    CONCAT(
                        COALESCE(p.nombre, ''),
                        CONCAT(
                            ' ',
                            CONCAT(
                                COALESCE(p.apellidoPaterno, ''),
                                CONCAT(' ', COALESCE(p.apellidoMaterno, ''))
                            )
                        )
                    )
                ) LIKE LOWER(CONCAT('%', :busqueda, '%')) OR
                LOWER(COALESCE(p.correo, '')) LIKE LOWER(CONCAT('%', :busqueda, '%')) OR
                LOWER(COALESCE(p.telefono, '')) LIKE LOWER(CONCAT('%', :busqueda, '%')) OR
                LOWER(COALESCE(ti.nombre, '')) LIKE LOWER(CONCAT('%', :busqueda, '%'))
          )
        """)
    Page<ProveedorModel> buscarFiltradoPaginado(
            @Param("activo") Boolean activo,
            @Param("tipoInsumo") String tipoInsumo,
            @Param("busqueda") String busqueda,
            Pageable pageable);

    @Query("""
        SELECT p
        FROM ProveedorModel p
        LEFT JOIN p.tipoInsumo ti
        WHERE (:activo IS NULL OR p.activo = :activo)
          AND (:tipoInsumo IS NULL OR LOWER(COALESCE(ti.codigo, '')) = LOWER(:tipoInsumo))
          AND (
                :busqueda IS NULL OR :busqueda = '' OR
                LOWER(COALESCE(p.razonSocial, '')) LIKE LOWER(CONCAT('%', :busqueda, '%')) OR
                LOWER(COALESCE(p.rfc, '')) LIKE LOWER(CONCAT('%', :busqueda, '%')) OR
                LOWER(
                    CONCAT(
                        COALESCE(p.nombre, ''),
                        CONCAT(
                            ' ',
                            CONCAT(
                                COALESCE(p.apellidoPaterno, ''),
                                CONCAT(' ', COALESCE(p.apellidoMaterno, ''))
                            )
                        )
                    )
                ) LIKE LOWER(CONCAT('%', :busqueda, '%')) OR
                LOWER(COALESCE(p.correo, '')) LIKE LOWER(CONCAT('%', :busqueda, '%')) OR
                LOWER(COALESCE(p.telefono, '')) LIKE LOWER(CONCAT('%', :busqueda, '%')) OR
                LOWER(COALESCE(ti.nombre, '')) LIKE LOWER(CONCAT('%', :busqueda, '%'))
          )
        """)
    List<ProveedorModel> buscarFiltrado(
            @Param("activo") Boolean activo,
            @Param("tipoInsumo") String tipoInsumo,
            @Param("busqueda") String busqueda);
     

     

    
    // (Opcional) si luego quieres activo+contacto:
    // List<ProveedorModel> findByActivoAndContactoContainingIgnoreCase(Boolean activo, String contacto);
}
