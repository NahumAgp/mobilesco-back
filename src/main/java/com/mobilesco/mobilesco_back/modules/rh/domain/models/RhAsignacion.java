package com.mobilesco.mobilesco_back.modules.rh.domain.models;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

@Entity @Table(name="rh_asignacion") @Getter @Setter
public class RhAsignacion {
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY) private Long id;
    @Column(name="empleado_id",nullable=false) private Long empleadoId;
    @Column(name="tipo_id",nullable=false) private Long tipoId;
    @Column(nullable=false) private Integer ejercicio;
    @Column(nullable=false,precision=8,scale=2) private BigDecimal dias;
    @Column(length=300) private String motivo;
    @Column(name="creado_por",nullable=false,length=190) private String creadoPor;
    @Column(name="fecha_registro",nullable=false) private LocalDateTime fechaRegistro;
    @PrePersist void registrar(){if(fechaRegistro==null)fechaRegistro=LocalDateTime.now();}
}
