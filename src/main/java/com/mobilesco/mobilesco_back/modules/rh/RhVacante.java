package com.mobilesco.mobilesco_back.modules.rh;

import java.time.LocalDate;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

@Entity @Table(name="rh_vacante") @Getter @Setter
public class RhVacante {
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY) private Long id;
    @Column(nullable=false,length=150) private String titulo;
    @Column(name="area_trabajo_id") private Long areaTrabajoId;
    @Column(nullable=false,length=20) private String estado;
    @Column(length=2000) private String descripcion;
    @Column(name="fecha_apertura",nullable=false) private LocalDate fechaApertura;
    @Column(name="fecha_cierre") private LocalDate fechaCierre;
}
