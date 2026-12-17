package com.mobilesco.mobilesco_back.modules.pedidoventa.infrastructure.in.api.dtos;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import lombok.*;

@Data @Builder
public class PedidoVentaResponseDTO {
    private Long id;
    private String folio;
    private String estado;
    private Long ordenProduccionId;
    private BigDecimal porcentajeFabricacion;
    private Long cotizacionId;
    private String cotizacionFolio;
    private Long clienteId;
    private String clienteNombre;
    private LocalDate fechaPedido;
    private LocalDate fechaCompromiso;
    private BigDecimal total;
    private String notas;
    private String creadoPor;
    private String actualizadoPor;
    private LocalDateTime fechaRegistro;
    private LocalDateTime fechaActualizacion;
    private Instant fechaCierre;
    private String cerradoPor;
    private Instant fechaCancelacion;
    private String canceladoPor;
    private LocalDate fechaLimitePago;
    /** Sólo se envía a quien puede ver cuentas por cobrar. */
    private VentaDTO.Cobro cobro;
    private List<Detalle> detalles;

    @Data @Builder
    public static class Detalle {
        private Long id;
        private Long productoId;
        private String sku;
        private String nombre;
        private String colorEstructura;
        private BigDecimal cantidadSolicitada;
        private BigDecimal cantidadProducida;
        private BigDecimal cantidadReservada;
        private BigDecimal cantidadEntregada;
        private BigDecimal pendienteProduccion;
        private BigDecimal precioUnitario;
        private BigDecimal importe;
    }
}
