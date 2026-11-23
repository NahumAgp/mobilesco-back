package com.mobilesco.mobilesco_back.modules.rh;

import java.time.LocalDateTime;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

@Entity @Table(name="rh_asistencia") @Getter @Setter
public class RhAsistencia {
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY) private Long id;
    @Column(name="empleado_id",nullable=false) private Long empleadoId;
    @Column(nullable=false) private LocalDateTime entrada;
    private LocalDateTime salida;
    @Column(nullable=false,length=20) private String origen;
    @Column(length=500) private String nota;
    @Column(name="registrado_por",nullable=false,length=190) private String registradoPor;
}
