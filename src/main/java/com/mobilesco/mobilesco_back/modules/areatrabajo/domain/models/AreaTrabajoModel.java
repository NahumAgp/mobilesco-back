package com.mobilesco.mobilesco_back.modules.areatrabajo.domain.models;

import java.time.LocalDateTime;

import com.mobilesco.mobilesco_back.modules.empleado.domain.models.EmpleadoModel;
import jakarta.persistence.Column;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Getter;
import lombok.Setter;

@Entity
@Table(
        name = "areas_trabajo",
        uniqueConstraints = {
                @UniqueConstraint(name = "uk_areas_trabajo_codigo", columnNames = "codigo"),
                @UniqueConstraint(name = "uk_areas_trabajo_nombre", columnNames = "nombre")
        }
)
@Getter
@Setter
public class AreaTrabajoModel {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 50)
    private String codigo;

    @Column(nullable = false, length = 120)
    private String nombre;

    @Column(length = 250)
    private String descripcion;

    @Column(nullable = false)
    private Boolean activo = true;

    /** Registra los avances del área. Si no hay responsable ni suplente, los registra cualquiera del área. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "responsable_empleado_id")
    private EmpleadoModel responsable;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "suplente_empleado_id")
    private EmpleadoModel suplente;

    @Column(name = "fecha_registro", nullable = false)
    private LocalDateTime fechaRegistro;

    @Column(name = "fecha_actualizacion")
    private LocalDateTime fechaActualizacion;

    @PrePersist
    public void prePersist() {
        if (fechaRegistro == null) {
            fechaRegistro = LocalDateTime.now();
        }
        if (activo == null) {
            activo = true;
        }
    }

    @PreUpdate
    public void preUpdate() {
        fechaActualizacion = LocalDateTime.now();
    }
}
