package com.mobilesco.mobilesco_back.modules.rh.infrastructure.in.api.dtos;

import java.math.BigDecimal;
import java.time.LocalDate;
import jakarta.validation.constraints.*;

public final class RhRequests {
    private RhRequests() {}

    public record Expediente(Long jefeId, @Size(max=150) String puesto, LocalDate fechaIngreso,
            @Size(max=150) String contactoEmergencia, @Size(max=30) String telefonoEmergencia,
            @Size(max=1000) String notas) {}
    public record Contrato(@NotNull Long empleadoId, @NotBlank @Size(max=30) String tipo,
            @NotNull LocalDate fechaInicio, LocalDate fechaFin,
            @DecimalMin("0.00") BigDecimal salario, @Size(max=30) String periodicidad,
            @Size(max=1000) String notas) {}
    public record Asignacion(@NotNull Long empleadoId, @NotNull Long tipoId,
            @NotNull @Min(2000) @Max(2100) Integer ejercicio,
            @NotNull @DecimalMin("0.01") BigDecimal dias, @Size(max=300) String motivo) {}
    public record Ausencia(@NotNull Long tipoId, @NotNull LocalDate desde,
            @NotNull LocalDate hasta, @Size(max=500) String motivo) {}
    public record Decision(@NotBlank String estado, @Size(max=500) String comentario) {}
    public record Feriado(@NotNull LocalDate fecha, @NotBlank @Size(max=150) String nombre) {}
    public record TipoAusencia(@NotBlank @Size(max=30) String codigo,
            @NotBlank @Size(max=100) String nombre, boolean requiereSaldo,
            boolean diasNaturales, boolean pagada, boolean activo) {}
    public record Vacante(@NotBlank @Size(max=150) String titulo, Long areaTrabajoId,
            @Size(max=2000) String descripcion) {}
    public record Candidatura(@NotBlank @Size(max=150) String nombre,
            @Email @Size(max=190) String email, @Size(max=30) String telefono,
            @Size(max=1000) String notas) {}
    public record Evaluacion(@NotNull Long empleadoId, @NotNull LocalDate periodoDesde,
            @NotNull LocalDate periodoHasta, @Size(max=2000) String objetivos,
            @Size(max=2000) String comentarios,
            @DecimalMin("0.00") @DecimalMax("5.00") BigDecimal calificacion) {}
}
