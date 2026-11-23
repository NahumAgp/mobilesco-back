package com.mobilesco.mobilesco_back.modules.centrotrabajo.domain.models;

import com.mobilesco.mobilesco_back.modules.shared.infrastructure.persistence.CostoDecimalConverter;
import jakarta.persistence.Convert;

import java.time.LocalDateTime;
import com.mobilesco.mobilesco_back.modules.areatrabajo.domain.models.AreaTrabajoModel;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(
    name = "centro_trabajo",
    uniqueConstraints = {
        @UniqueConstraint(name = "uk_centro_trabajo_codigo", columnNames = {"codigo"})
    }
)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CentroTrabajoModel {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "codigo", nullable = false, length = 20)
    private String codigo;           // "SIERRA-01", "INYEC-03", "ENSAM-01"

    @Column(name = "nombre", nullable = false, length = 100)
    private String nombre;            // "Sierra industrial", "Inyectora #3", "Mesa de ensamble"

    @Column(name = "descripcion", length = 255)
    private String descripcion;

    @ManyToOne
    @JoinColumn(name = "area_trabajo_id")
    private AreaTrabajoModel areaTrabajo;

    @Convert(converter = CostoDecimalConverter.class)
    @Column(name = "costo_hora", nullable = false, precision = 18, scale = 6)
    private Double costoHora;          // $330 por hora (incluye energía, mantenimiento, depreciación)

    @Convert(converter = CostoDecimalConverter.class)
    @Column(name = "costo_minuto", precision = 18, scale = 6)
    private Double costoMinuto;

    @Column(name = "capacidad_diaria")
    private Double capacidadDiaria;     // 200 cortes por día, 100 sillas por día

    @Column(name = "unidad_capacidad", length = 50)
    private String unidadCapacidad;     // "cortes", "piezas", "sillas", "horas"

    @Column(name = "horas_disponibles_dia")
    private Double horasDisponiblesDia; // 8 horas, 16 horas (doble turno)

    @Column(name = "enlace_drive_reporte", length = 500)
    private String enlaceDriveReporte;

    @Column(name = "activo")
    @Builder.Default
    private Boolean activo = true;

    @Column(name = "fecha_registro", nullable = false, updatable = false)
    private LocalDateTime fechaRegistro;

    @Column(name = "fecha_actualizacion", nullable = false)
    private LocalDateTime fechaActualizacion;

    @PrePersist
    protected void prePersist() {
        LocalDateTime now = LocalDateTime.now();
        fechaRegistro = now;
        fechaActualizacion = now;
    }

    @PreUpdate
    protected void preUpdate() {
        fechaActualizacion = LocalDateTime.now();
    }
}
