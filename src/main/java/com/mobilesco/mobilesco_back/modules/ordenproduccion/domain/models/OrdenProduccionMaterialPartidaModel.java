package com.mobilesco.mobilesco_back.modules.ordenproduccion.domain.models;

import java.math.BigDecimal;
import jakarta.persistence.*;
import lombok.*;

@Entity @Table(name="orden_produccion_material_partida")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class OrdenProduccionMaterialPartidaModel {
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY) private Long id;
    @ManyToOne(optional=false) @JoinColumn(name="orden_detalle_id",nullable=false) private OrdenProduccionDetalleModel detalle;
    @Column(name="insumo_id",nullable=false) private Long insumoId;
    @Column(name="codigo_snapshot",nullable=false,length=150) private String codigoSnapshot;
    @Column(name="nombre_snapshot",nullable=false,length=150) private String nombreSnapshot;
    @Column(name="unidad_snapshot",nullable=false,length=20) private String unidadSnapshot;
    @Column(name="cantidad_requerida",nullable=false,precision=16,scale=4) private BigDecimal cantidadRequerida;
}
