package com.mobilesco.mobilesco_back.modules.rh.domain.models;
import java.time.LocalDate;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
@Entity @Table(name="rh_feriado") @Getter @Setter
public class RhFeriado {
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY) private Long id;
    @Column(nullable=false,unique=true) private LocalDate fecha;
    @Column(nullable=false,length=150) private String nombre;
}
