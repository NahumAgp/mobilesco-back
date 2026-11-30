package com.mobilesco.mobilesco_back.modules.rh.domain.models;

import java.time.LocalDateTime;
import jakarta.persistence.*;
import com.mobilesco.mobilesco_back.modules.rh.domain.enums.EtapaCandidatura;
import lombok.Getter;
import lombok.Setter;

@Entity @Table(name="rh_candidatura") @Getter @Setter
public class RhCandidatura {
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY) private Long id;
    @Column(name="vacante_id",nullable=false) private Long vacanteId;
    @Column(nullable=false,length=150) private String nombre;
    @Column(length=190) private String email;
    @Column(length=30) private String telefono;
    @Enumerated(EnumType.STRING) @Column(nullable=false,length=30) private EtapaCandidatura etapa;
    @Column(length=1000) private String notas;
    @Column(name="fecha_registro",nullable=false) private LocalDateTime fechaRegistro;
    @PrePersist void registrar(){if(fechaRegistro==null)fechaRegistro=LocalDateTime.now();}
}
