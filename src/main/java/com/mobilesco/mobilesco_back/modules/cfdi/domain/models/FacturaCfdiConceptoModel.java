package com.mobilesco.mobilesco_back.modules.cfdi.domain.models;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import com.mobilesco.mobilesco_back.modules.compra.domain.models.DetalleCompraModel;
import com.mobilesco.mobilesco_back.modules.insumo.domain.models.InsumoModel;
import com.mobilesco.mobilesco_back.modules.unidadmedida.domain.models.UnidadMedidaModel;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

@Entity
@Table(name = "factura_cfdi_concepto")
@Getter
@Setter
public class FacturaCfdiConceptoModel {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "factura_id", nullable = false)
    private FacturaCfdiModel factura;

    @Column(name = "numero_linea", nullable = false)
    private Integer numeroLinea;

    @Column(name = "clave_prod_serv", nullable = false, length = 10)
    private String claveProdServ;

    @Column(name = "no_identificacion", length = 100)
    private String noIdentificacion;

    @Column(nullable = false, precision = 18, scale = 6)
    private BigDecimal cantidad;

    @Column(name = "clave_unidad", nullable = false, length = 10)
    private String claveUnidad;

    @Column(length = 50)
    private String unidad;

    @Column(nullable = false, length = 1000)
    private String descripcion;

    @Column(name = "valor_unitario", nullable = false, precision = 18, scale = 6)
    private BigDecimal valorUnitario;

    @Column(nullable = false, precision = 18, scale = 6)
    private BigDecimal importe;

    @Column(precision = 18, scale = 6)
    private BigDecimal descuento;

    @Column(name = "impuestos_trasladados", precision = 18, scale = 6)
    private BigDecimal impuestosTrasladados;

    @Column(name = "impuestos_retenidos", precision = 18, scale = 6)
    private BigDecimal impuestosRetenidos;

    @Column(name = "clave_busqueda", nullable = false, length = 160)
    private String claveBusqueda;

    @Column(name = "estado_conciliacion", nullable = false, length = 20)
    private String estadoConciliacion = EstadosCfdi.CONCEPTO_PENDIENTE;

    @Column(name = "origen_sugerencia", length = 20)
    private String origenSugerencia;

    @Column(name = "puntaje_sugerencia", precision = 6, scale = 4)
    private BigDecimal puntajeSugerencia;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "insumo_id")
    private InsumoModel insumo;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "unidad_compra_id")
    private UnidadMedidaModel unidadCompra;

    @Column(name = "factor_conversion", precision = 18, scale = 6)
    private BigDecimal factorConversion;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "equivalencia_id")
    private InsumoProveedorEquivalenciaModel equivalencia;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "detalle_compra_id")
    private DetalleCompraModel detalleCompra;

    @Column(name = "conciliado_por", length = 150)
    private String conciliadoPor;

    @Column(name = "fecha_conciliacion")
    private LocalDateTime fechaConciliacion;

    /** Importe neto de la partida (importe menos descuento), sin impuestos. */
    public BigDecimal importeNeto() {
        return importe.subtract(descuento == null ? BigDecimal.ZERO : descuento);
    }

    public boolean resuelto() {
        return EstadosCfdi.CONCEPTO_CONFIRMADO.equals(estadoConciliacion)
                || EstadosCfdi.CONCEPTO_IGNORADO.equals(estadoConciliacion);
    }

    public void limpiarAsignacion() {
        insumo = null;
        unidadCompra = null;
        factorConversion = null;
        equivalencia = null;
        origenSugerencia = null;
        puntajeSugerencia = null;
        conciliadoPor = null;
        fechaConciliacion = null;
    }
}
