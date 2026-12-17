package com.mobilesco.mobilesco_back.modules.productoterminado.infrastructure.in.api.dtos;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import jakarta.validation.constraints.*;

public final class ProductoTerminadoDTO {
    private ProductoTerminadoDTO() {}

    public enum TipoAjuste { ENTRADA, SALIDA }

    /** Conteo inicial o corrección de piezas libres. */
    public record Ajuste(
            @NotNull(message = "Elige el producto") Long productoId,
            @NotBlank(message = "Captura el color") @Size(max = 60) String color,
            @NotNull(message = "Elige si entra o sale") TipoAjuste tipo,
            @NotNull(message = "Captura la cantidad") @Positive(message = "La cantidad debe ser mayor a cero")
            @Digits(integer = 11, fraction = 0, message = "La cantidad debe ser un número entero") BigDecimal cantidad,
            @NotBlank(message = "Escribe el motivo") @Size(max = 450) String motivo) {}

    public record Movimiento(Long id, String tipo, BigDecimal cantidad, BigDecimal existenciaAnterior,
            BigDecimal existenciaNueva, String pedidoFolio, String ordenFolio, String observaciones,
            String usuario, LocalDateTime fechaRegistro) {}
}
