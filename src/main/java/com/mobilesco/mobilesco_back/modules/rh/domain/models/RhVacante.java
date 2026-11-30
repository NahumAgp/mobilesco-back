package com.mobilesco.mobilesco_back.modules.rh.domain.models;

import java.time.LocalDate;
import jakarta.persistence.*;
import com.mobilesco.mobilesco_back.modules.rh.domain.enums.EstadoVacante;
import lombok.Getter;
import lombok.Setter;

@Entity @Table(name="rh_vacante") @Getter @Setter
public class RhVacante {
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY) private Long id;
    @Column(nullable=false,length=150) private String titulo;
    @Column(name="area_trabajo_id") private Long areaTrabajoId;
    @Enumerated(EnumType.STRING) @Column(nullable=false,length=20) private EstadoVacante estado;
    @Column(length=2000) private String descripcion;
    @Column(name="fecha_apertura",nullable=false) private LocalDate fechaApertura;
    @Column(name="fecha_cierre") private LocalDate fechaCierre;
}
