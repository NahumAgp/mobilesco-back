package com.mobilesco.mobilesco_back.modules.ordenproduccion.infrastructure.in.api.dtos;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.Instant;
import java.util.List;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

public record TrabajoAreaDTO(
    Long operacionId, Long ordenId, String ordenFolio, String pedidoFolio,
    Long partidaId, String sku, String producto, Long areaId, String area,
    String centroTrabajo, String operacion, int secuencia, String estado,
    BigDecimal cantidadPlaneada, BigDecimal cantidadCompletada, BigDecimal cantidadDisponible,
    int repeticionesPlaneadas, String instruccionesTecnicas, String indicacionesCorte,
    String indicacionesDoblez, String criteriosCalidad,
    LocalDate fechaCompromiso, List<Material> materiales, boolean propia, boolean registrable
) {
    public record Material(String codigo, String nombre, String unidad, BigDecimal cantidadRequerida) {}
    public record Resumen(String area, BigDecimal piezasHoy, BigDecimal piezasSemana, List<Avance> recientes) {}
    public record Avance(Long id, String ordenFolio, String producto, String operacion, String area,
                         BigDecimal cantidad, String usuario, String trabajador, String observaciones, Instant fecha) {}
    /** Avances de una o varias operaciones que se guardan juntos. */
    /** {@code empleadoId} es el trabajador que hizo las piezas de todas las cantidades. */
    public record Registro(@NotBlank String solicitudId, @Size(max=500) String observaciones,
                           @NotNull(message="Elige quién hizo las piezas") Long empleadoId,
                           @NotEmpty(message="Captura al menos una cantidad") @Size(max=500) List<@Valid Cantidad> avances) {}
    public record Cantidad(@NotNull Long operacionId,
                           @NotNull @DecimalMin("0.001") @Digits(integer=11, fraction=3) BigDecimal cantidad) {}
}
