package com.mobilesco.mobilesco_back.modules.pedidoventa.domain.models;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

import jakarta.persistence.*;
import lombok.*;

@Entity
@Table(name = "pago_venta")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class PagoVentaModel {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false) @JoinColumn(name = "pedido_venta_id", nullable = false)
    private PedidoVentaModel pedido;
    @Column(name = "solicitud_id", nullable = false, unique = true, updatable = false, length = 36)
    private String solicitudId;
    @Enumerated(EnumType.STRING) @Column(nullable = false, length = 20)
    private TipoPagoVenta tipo;
    @Column(name = "fecha_pago", nullable = false)
    private LocalDate fechaPago;
    @Column(nullable = false, precision = 14, scale = 2)
    private BigDecimal monto;
    @Column(name = "metodo_pago", nullable = false, length = 60)
    private String metodoPago;
    @Column(length = 120)
    private String referencia;
    @Column(length = 500)
    private String observaciones;
    @Column(name = "registrado_por", nullable = false, length = 150)
    private String registradoPor;
    @Column(name = "fecha_registro", nullable = false, updatable = false)
    private LocalDateTime fechaRegistro;
    @Column(name = "anulado_por", length = 150)
    private String anuladoPor;
    @Column(name = "fecha_anulacion")
    private LocalDateTime fechaAnulacion;
    @Column(name = "motivo_anulacion", length = 500)
    private String motivoAnulacion;

    @PrePersist void prePersist() { fechaRegistro = LocalDateTime.now(); }
}
