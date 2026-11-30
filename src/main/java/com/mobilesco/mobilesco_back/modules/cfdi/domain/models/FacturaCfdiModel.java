package com.mobilesco.mobilesco_back.modules.cfdi.domain.models;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import com.mobilesco.mobilesco_back.modules.compra.domain.models.CompraModel;
import com.mobilesco.mobilesco_back.modules.proveedor.domain.models.ProveedorModel;

import jakarta.persistence.Basic;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Lob;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.Getter;
import lombok.Setter;

@Entity
@Table(name = "factura_cfdi")
@Getter
@Setter
public class FacturaCfdiModel {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 36)
    private String uuid;

    @Column(name = "version_cfdi", nullable = false, length = 5)
    private String versionCfdi;

    @Column(length = 25)
    private String serie;

    @Column(length = 40)
    private String folio;

    @Column(name = "fecha_emision", nullable = false)
    private LocalDateTime fechaEmision;

    @Column(name = "fecha_timbrado")
    private LocalDateTime fechaTimbrado;

    @Column(name = "tipo_comprobante", nullable = false, length = 2)
    private String tipoComprobante;

    @Column(name = "emisor_rfc", nullable = false, length = 13)
    private String emisorRfc;

    @Column(name = "emisor_nombre", length = 300)
    private String emisorNombre;

    @Column(name = "emisor_regimen", length = 5)
    private String emisorRegimen;

    @Column(name = "receptor_rfc", nullable = false, length = 13)
    private String receptorRfc;

    @Column(name = "receptor_nombre", length = 300)
    private String receptorNombre;

    @Column(name = "receptor_uso_cfdi", length = 5)
    private String receptorUsoCfdi;

    @Column(nullable = false, length = 5)
    private String moneda;

    @Column(name = "tipo_cambio", precision = 18, scale = 6)
    private BigDecimal tipoCambio;

    @Column(name = "forma_pago", length = 5)
    private String formaPago;

    @Column(name = "metodo_pago", length = 5)
    private String metodoPago;

    @Column(nullable = false, precision = 18, scale = 6)
    private BigDecimal subtotal;

    @Column(precision = 18, scale = 6)
    private BigDecimal descuento;

    @Column(name = "total_impuestos_trasladados", precision = 18, scale = 6)
    private BigDecimal totalImpuestosTrasladados;

    @Column(name = "total_impuestos_retenidos", precision = 18, scale = 6)
    private BigDecimal totalImpuestosRetenidos;

    @Column(nullable = false, precision = 18, scale = 6)
    private BigDecimal total;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "proveedor_id")
    private ProveedorModel proveedor;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "compra_id")
    private CompraModel compra;

    @Column(nullable = false, length = 25)
    private String estado;

    @Column(name = "estado_sat", nullable = false, length = 20)
    private String estadoSat = EstadosCfdi.SAT_NO_VERIFICADO;

    @Column(name = "fecha_estado_sat")
    private LocalDateTime fechaEstadoSat;

    @Lob
    @Basic(fetch = FetchType.LAZY)
    @Column(name = "xml_contenido", nullable = false, columnDefinition = "LONGBLOB")
    private byte[] xmlContenido;

    @Column(name = "xml_sha256", nullable = false, length = 64)
    private String xmlSha256;

    @Column(name = "nombre_archivo", nullable = false, length = 128)
    private String nombreArchivo;

    @Column(name = "importado_por", nullable = false, length = 150)
    private String importadoPor;

    @Column(name = "fecha_importacion", nullable = false, updatable = false)
    private LocalDateTime fechaImportacion;

    @Column(name = "fecha_actualizacion", nullable = false)
    private LocalDateTime fechaActualizacion;

    @Version
    private Long version;

    @OneToMany(mappedBy = "factura", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("numeroLinea ASC")
    private List<FacturaCfdiConceptoModel> conceptos = new ArrayList<>();

    public boolean canceladaAnteSat() {
        return EstadosCfdi.SAT_CANCELADO.equals(estadoSat);
    }

    public boolean cerrada() {
        return estado != null && EstadosCfdi.FACTURA_CERRADA.contains(estado);
    }

    @PrePersist
    protected void prePersist() {
        LocalDateTime ahora = LocalDateTime.now();
        fechaImportacion = ahora;
        fechaActualizacion = ahora;
    }

    @PreUpdate
    protected void preUpdate() {
        fechaActualizacion = LocalDateTime.now();
    }
}
