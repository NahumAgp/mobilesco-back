package com.mobilesco.mobilesco_back.modules.rh.domain.models;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

@Entity @Table(name="rh_tipo_ausencia") @Getter @Setter
public class RhTipoAusencia {
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY) private Long id;
    @Column(nullable=false,length=30,unique=true) private String codigo;
    @Column(nullable=false,length=100) private String nombre;
    @Column(name="requiere_saldo",nullable=false) private boolean requiereSaldo;
    @Column(name="dias_naturales",nullable=false) private boolean diasNaturales;
    @Column(nullable=false) private boolean pagada;
    @Column(nullable=false) private boolean activo;
}
