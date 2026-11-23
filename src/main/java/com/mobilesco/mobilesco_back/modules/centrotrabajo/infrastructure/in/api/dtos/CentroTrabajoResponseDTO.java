package com.mobilesco.mobilesco_back.modules.centrotrabajo.infrastructure.in.api.dtos;

import java.time.LocalDateTime;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CentroTrabajoResponseDTO {
    private Long id;
    private String codigo;
    private String nombre;
    private String descripcion;
    private Long areaTrabajoId;
    private String areaTrabajoNombre;
    private Double costoHora;
    private Double costoMinuto;
    private Double capacidadDiaria;
    private String unidadCapacidad;
    private Double horasDisponiblesDia;
    private String enlaceDriveReporte;
    private Boolean activo;
    private LocalDateTime fechaRegistro;
    private LocalDateTime fechaActualizacion;
}
