package com.mobilesco.mobilesco_back.modules.rh.domain.models;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import jakarta.persistence.*;
import com.mobilesco.mobilesco_back.modules.rh.domain.enums.EstadoContrato;
import lombok.Getter;
import lombok.Setter;

@Entity @Table(name="rh_contrato") @Getter @Setter
public class RhContrato {
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY) private Long id;
    @Column(name="empleado_id",nullable=false) private Long empleadoId;
    @Column(nullable=false,length=30) private String tipo;
    @Column(name="fecha_inicio",nullable=false) private LocalDate fechaInicio;
    @Column(name="fecha_fin") private LocalDate fechaFin;
    @Column(precision=16,scale=2) private BigDecimal salario;
    @Column(length=30) private String periodicidad;
    @Enumerated(EnumType.STRING) @Column(nullable=false,length=20) private EstadoContrato estado;
    @Column(length=1000) private String notas;
    @Column(name="fecha_registro",nullable=false) private LocalDateTime fechaRegistro;
    @PrePersist void registrar(){if(fechaRegistro==null)fechaRegistro=LocalDateTime.now();}
}
