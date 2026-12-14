package com.mobilesco.mobilesco_back.modules.pedidoventa.infrastructure.in.api.dtos;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import com.mobilesco.mobilesco_back.modules.pedidoventa.domain.models.TipoHojaVenta;
import com.mobilesco.mobilesco_back.modules.pedidoventa.domain.models.TipoPagoVenta;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

public final class VentaDTO {
    private VentaDTO() {}

    public record Cobro(BigDecimal pagado, BigDecimal saldo, LocalDate fechaLimitePago, String estado) {}

    public record Pago(Long id, TipoPagoVenta tipo, LocalDate fechaPago, BigDecimal monto, String metodoPago,
            String referencia, String observaciones, String registradoPor, Instant fechaRegistro,
            String anuladoPor, Instant fechaAnulacion, String motivoAnulacion) {}

    public record Cuenta(Cobro cobro, List<Pago> pagos) {}

    public record Entrega(Long id, String producto, BigDecimal cantidad, String registradoPor, Instant fechaRegistro) {}

    public record Vendedor(String nombre, long ventas, BigDecimal monto) {}

    public record Resumen(LocalDate desde, LocalDate hasta, BigDecimal vendido, BigDecimal cobrado,
            BigDecimal porCobrar, BigDecimal vencido, List<Vendedor> vendedores) {}

    public record NuevoPago(
            @NotBlank @Size(max = 36) String solicitudId,
            @NotNull(message = "Elige si es anticipo o pago") TipoPagoVenta tipo,
            @NotNull(message = "Captura la fecha del pago") LocalDate fechaPago,
            @NotNull(message = "Captura el monto") @Positive(message = "El monto debe ser mayor a cero")
            @Digits(integer = 12, fraction = 2, message = "El monto admite hasta dos decimales") BigDecimal monto,
            @NotBlank(message = "Elige el método de pago") @Size(max = 60) String metodoPago,
            @Size(max = 120) String referencia,
            @Size(max = 500) String observaciones) {}

    public record Anulacion(@NotBlank(message = "Escribe el motivo") @Size(max = 500) String motivo) {}

    public record FechaLimite(LocalDate fechaLimitePago) {}

    public record NuevaEntrega(@NotEmpty(message = "Captura al menos una cantidad") List<@Valid Partida> partidas) {
        public record Partida(@NotNull Long detalleId,
                @NotNull @Positive(message = "La cantidad debe ser mayor a cero")
                @Digits(integer = 11, fraction = 3) BigDecimal cantidad) {}
    }

    /** Hoja membretada usada para imprimir un documento de la venta. */
    public record FolioHoja(Long id, TipoHojaVenta tipo, String folio, String registradoPor, Instant fechaRegistro) {}

    /** Hojas usadas por la venta (de la más reciente a la más antigua) y el folio que sigue en cada formato. */
    public record FoliosHoja(List<FolioHoja> registros, Map<TipoHojaVenta, String> siguientes) {}

    public record NuevoFolioHoja(
            @NotNull(message = "Elige el formato") TipoHojaVenta tipo,
            @NotBlank(message = "Captura el folio de la hoja") @Size(max = 30, message = "El folio admite hasta 30 caracteres") String folio,
            @Min(value = 1, message = "Indica cuántas hojas ocupa") @Max(value = 50, message = "Son demasiadas hojas") Integer hojas) {}

    /** Configuración de un formato membretado. `diseno` es el JSON del editor; vacío usa el acomodo original. */
    public record FormatoMembretado(TipoHojaVenta tipo, String folioSiguiente, String diseno, Instant fechaFondo) {}

    public record FolioFormato(
            @NotBlank(message = "Captura el folio de la siguiente hoja") @Size(max = 30, message = "El folio admite hasta 30 caracteres") String folio) {}

    public record DisenoFormato(@Size(max = 60000, message = "El diseño es demasiado grande") String diseno) {}
}
