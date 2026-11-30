package com.mobilesco.mobilesco_back.modules.rh.domain.models;

import java.time.LocalDate;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

@Entity @Table(name="rh_expediente") @Getter @Setter
public class RhExpediente {
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY) private Long id;
    @Column(name="empleado_id",nullable=false,unique=true) private Long empleadoId;
    @Column(name="jefe_id") private Long jefeId;
    @Column(length=150) private String puesto;
    @Column(name="fecha_ingreso") private LocalDate fechaIngreso;
    @Column(name="contacto_emergencia",length=150) private String contactoEmergencia;
    @Column(name="telefono_emergencia",length=30) private String telefonoEmergencia;
    @Column(length=1000) private String notas;
}
