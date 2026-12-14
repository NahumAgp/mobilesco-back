package com.mobilesco.mobilesco_back.modules.pedidoventa.domain.models;

import java.time.LocalDateTime;

import jakarta.persistence.*;
import lombok.*;

/** Hoja membretada (ya foliada de imprenta) en la que se imprimió un documento de la venta. */
@Entity
@Table(name = "folio_hoja_venta")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class FolioHojaVentaModel {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false) @JoinColumn(name = "pedido_venta_id", nullable = false)
    private PedidoVentaModel pedido;
    @Enumerated(EnumType.STRING) @Column(nullable = false, length = 30)
    private TipoHojaVenta tipo;
    @Column(nullable = false, length = 30)
    private String folio;
    @Column(name = "registrado_por", nullable = false, length = 150)
    private String registradoPor;
    @Column(name = "fecha_registro", nullable = false, updatable = false)
    private LocalDateTime fechaRegistro;

    @PrePersist void prePersist() { if (fechaRegistro == null) fechaRegistro = LocalDateTime.now(); }
}
