package com.mobilesco.mobilesco_back.modules.ordenproduccion.domain.models;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import com.mobilesco.mobilesco_back.modules.empleado.domain.models.EmpleadoModel;
import jakarta.persistence.*;
import lombok.*;

@Entity
@Table(name="orden_produccion_avance_operacion")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class OrdenProduccionAvanceOperacionModel {
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY) private Long id;
    @ManyToOne(optional=false) @JoinColumn(name="operacion_orden_id", nullable=false)
    private OrdenProduccionOperacionModel operacionOrden;
    @Column(name="solicitud_id", nullable=false, unique=true, length=36) private String solicitudId;
    @Column(nullable=false, precision=14, scale=3) private BigDecimal cantidad;
    @Column(nullable=false, length=150) private String usuario;
    /** Trabajador que hizo las piezas; {@link #usuario} es quien lo capturó. */
    @ManyToOne(fetch=FetchType.LAZY) @JoinColumn(name="empleado_id") private EmpleadoModel empleado;
    @Column(length=500) private String observaciones;
    @Column(name="fecha_registro", nullable=false, updatable=false) private LocalDateTime fechaRegistro;
    @PrePersist void prePersist(){if(fechaRegistro==null) fechaRegistro=LocalDateTime.now();}
}
