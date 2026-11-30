package com.mobilesco.mobilesco_back.modules.cfdi.domain.models;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import com.mobilesco.mobilesco_back.modules.insumo.domain.models.InsumoModel;
import com.mobilesco.mobilesco_back.modules.proveedor.domain.models.ProveedorModel;
import com.mobilesco.mobilesco_back.modules.unidadmedida.domain.models.UnidadMedidaModel;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.Getter;
import lombok.Setter;

/**
 * Relación aprobada entre el código/descripción que usa un proveedor en sus CFDI y un insumo
 * del catálogo interno. El código del proveedor nunca sustituye al código interno: sólo sirve
 * para reconocer el concepto en futuras importaciones.
 */
@Entity
@Table(name = "insumo_proveedor_equivalencia")
@Getter
@Setter
public class InsumoProveedorEquivalenciaModel {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "proveedor_id", nullable = false)
    private ProveedorModel proveedor;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "insumo_id", nullable = false)
    private InsumoModel insumo;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "unidad_compra_id", nullable = false)
    private UnidadMedidaModel unidadCompra;

    @Column(name = "factor_conversion", nullable = false, precision = 18, scale = 6)
    private BigDecimal factorConversion;

    @Column(name = "codigo_externo", length = 100)
    private String codigoExterno;

    @Column(name = "clave_prod_serv", length = 10)
    private String claveProdServ;

    @Column(name = "clave_unidad", length = 10)
    private String claveUnidad;

    @Column(name = "descripcion_externa", length = 1000)
    private String descripcionExterna;

    @Column(name = "clave_busqueda", nullable = false, length = 160)
    private String claveBusqueda;

    @Column(name = "clave_activa", length = 180)
    private String claveActiva;

    @Column(nullable = false, length = 20)
    private String estado;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "reemplazada_por_id")
    private InsumoProveedorEquivalenciaModel reemplazadaPor;

    @Column(name = "aprobado_por", nullable = false, length = 150)
    private String aprobadoPor;

    @Column(name = "fecha_aprobacion", nullable = false)
    private LocalDateTime fechaAprobacion;

    @Column(name = "desactivado_por", length = 150)
    private String desactivadoPor;

    @Column(name = "fecha_desactivacion")
    private LocalDateTime fechaDesactivacion;

    @Column(name = "fecha_registro", nullable = false, updatable = false)
    private LocalDateTime fechaRegistro;

    @Version
    private Long version;

    public static String claveActiva(Long proveedorId, String claveBusqueda) {
        return proveedorId + "|" + claveBusqueda;
    }

    public boolean activa() {
        return EstadosCfdi.EQUIVALENCIA_ACTIVA.equals(estado);
    }

    public void retirar(String nuevoEstado, String usuario) {
        estado = nuevoEstado;
        claveActiva = null;
        desactivadoPor = usuario;
        fechaDesactivacion = LocalDateTime.now();
    }

    @PrePersist
    protected void prePersist() {
        fechaRegistro = LocalDateTime.now();
    }
}
