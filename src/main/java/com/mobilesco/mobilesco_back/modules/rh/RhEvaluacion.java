package com.mobilesco.mobilesco_back.modules.rh;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

@Entity @Table(name="rh_evaluacion") @Getter @Setter
public class RhEvaluacion {
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY) private Long id;
    @Column(name="empleado_id",nullable=false) private Long empleadoId;
    @Column(name="periodo_desde",nullable=false) private LocalDate periodoDesde;
    @Column(name="periodo_hasta",nullable=false) private LocalDate periodoHasta;
    @Column(nullable=false,length=20) private String estado;
    @Column(length=2000) private String objetivos;
    @Column(length=2000) private String comentarios;
    @Column(precision=4,scale=2) private BigDecimal calificacion;
    @Column(nullable=false,length=190) private String evaluador;
    @Column(name="fecha_registro",nullable=false) private LocalDateTime fechaRegistro;
    @PrePersist void registrar(){if(fechaRegistro==null)fechaRegistro=LocalDateTime.now();}
}
