package com.mobilesco.mobilesco_back.modules.rh.domain.models;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import jakarta.persistence.*;
import com.mobilesco.mobilesco_back.modules.rh.domain.enums.EstadoAusencia;
import lombok.Getter;
import lombok.Setter;

@Entity @Table(name="rh_ausencia") @Getter @Setter
public class RhAusencia {
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY) private Long id;
    @Column(name="empleado_id",nullable=false) private Long empleadoId;
    @Column(name="tipo_id",nullable=false) private Long tipoId;
    @Column(nullable=false) private LocalDate desde;
    @Column(nullable=false) private LocalDate hasta;
    @Column(nullable=false,precision=8,scale=2) private BigDecimal dias;
    @Enumerated(EnumType.STRING) @Column(nullable=false,length=20) private EstadoAusencia estado;
    @Column(length=500) private String motivo;
    @Column(name="comentario_resolucion",length=500) private String comentarioResolucion;
    @Column(name="creado_por",nullable=false,length=190) private String creadoPor;
    @Column(name="resuelto_por",length=190) private String resueltoPor;
    @Column(name="fecha_resolucion") private LocalDateTime fechaResolucion;
    @Column(name="fecha_registro",nullable=false) private LocalDateTime fechaRegistro;
    @PrePersist void registrar(){if(fechaRegistro==null)fechaRegistro=LocalDateTime.now();}
}
