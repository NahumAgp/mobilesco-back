package com.mobilesco.mobilesco_back.modules.compra.domain.models;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import com.mobilesco.mobilesco_back.modules.proveedor.domain.models.ProveedorModel;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "compra")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CompraModel {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    public Long getId() {
        return id;
    }

    @Column(name = "folio", length = 50)
    private String folio;

    @Column(name = "fecha_compra", nullable = false)
    private LocalDate fechaCompra;

    @Column(name = "fecha_recepcion")
    private LocalDate fechaRecepcion;

    // 🔴 RELACIÓN CON PROVEEDOR (usando tu clase)
    @ManyToOne
    @JoinColumn(name = "proveedor_id", nullable = false, 
                foreignKey = @ForeignKey(name = "fk_compra_proveedor"))
    private ProveedorModel proveedor;

    @Column(name = "tipo_documento", length = 30)
    private String tipoDocumento;

    @Column(name = "numero_documento", length = 50)
    private String numeroDocumento;

    @Column(name = "metodo_pago", length = 60)
    private String metodoPago;

    @Column(name = "subtotal")
    private Double subtotal;

    @Column(name = "impuesto")
    private Double impuesto;

    @Column(name = "total")
    private Double total;

    @Column(name = "observaciones", length = 500)
    private String observaciones;

    @Column(name = "entregado_por", length = 150)
    private String entregadoPor;

    @Column(name = "realizado_por", length = 150)
    private String realizadoPor;

    @Column(name = "comprobante_id", length = 36)
    private String comprobanteId;

    @Column(name = "comprobante_nombre", length = 128)
    private String comprobanteNombre;

    @Column(name = "estado", length = 20)
    @Builder.Default
    private String estado = "PENDIENTE";

    @Column(nullable = false)
    @Builder.Default
    private Boolean activo = true;

    @Column(name = "fecha_registro", nullable = false, updatable = false)
    private LocalDateTime fechaRegistro;

    @Column(name = "fecha_actualizacion", nullable = false)
    private LocalDateTime fechaActualizacion;

    @OneToMany(mappedBy = "compra", cascade = CascadeType.ALL, orphanRemoval = true)
    @Builder.Default
    private List<DetalleCompraModel> detalles = new ArrayList<>();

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
