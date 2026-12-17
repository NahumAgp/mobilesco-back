package com.mobilesco.mobilesco_back.modules.productoterminado.domain.models;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import com.mobilesco.mobilesco_back.modules.producto.domain.models.ProductoModel;
import jakarta.persistence.*;
import lombok.*;

@Entity
@Table(name = "inventario_producto_terminado", uniqueConstraints = @UniqueConstraint(name = "uk_inventario_pt_producto_color", columnNames = {"producto_id", "color"}))
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class InventarioProductoTerminadoModel {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(optional = false) @JoinColumn(name = "producto_id", nullable = false)
    private ProductoModel producto;
    /** Color de estructura; {@code SIN COLOR} en existencias anteriores a la separación por color. */
    @Column(nullable = false, length = 60)
    private String color;
    @Column(nullable = false, precision = 14, scale = 3)
    private BigDecimal existencia;
    @Column(nullable = false, precision = 14, scale = 3)
    private BigDecimal reservado;
    @Column(name = "fecha_actualizacion", nullable = false)
    private LocalDateTime fechaActualizacion;
    @PrePersist @PreUpdate void touch() { fechaActualizacion = LocalDateTime.now(); }
}
