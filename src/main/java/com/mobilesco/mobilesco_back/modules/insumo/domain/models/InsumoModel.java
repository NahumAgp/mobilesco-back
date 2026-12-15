package com.mobilesco.mobilesco_back.modules.insumo.domain.models;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import jakarta.persistence.CascadeType;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import com.fasterxml.jackson.annotation.JsonIgnore;

import com.mobilesco.mobilesco_back.modules.almacen.domain.models.AlmacenModel;
import com.mobilesco.mobilesco_back.modules.unidadmedida.domain.models.UnidadMedidaModel;
import com.mobilesco.mobilesco_back.modules.shared.infrastructure.persistence.CostoDecimalConverter;

import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import jakarta.persistence.UniqueConstraint;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(
    name = "insumo",
    uniqueConstraints = {
        @UniqueConstraint(name = "uk_insumo_nombre", columnNames = {"nombre"})
    }
)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class InsumoModel {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "codigo", nullable = false, length = 150)
    private String codigo;

    @Column(name = "codigo_barras", unique = true, length = 13)
    private String codigoBarras;

    @Column(name = "nombre", nullable = false, length = 150)
    private String nombre;

    @Column(name = "descripcion", length = 500)
    private String descripcion;

    /** Almacen fisico donde vive el insumo; null solo en conjuntos (no tienen existencias). */
    @ManyToOne
    @JoinColumn(name = "almacen_id", foreignKey = @ForeignKey(name = "fk_insumo_almacen"))
    private AlmacenModel almacen;

    //Ubicacion dentro del almacen
    private String ubicacion;
    private String fila;
    private String columna;

    @Convert(converter = CostoDecimalConverter.class)
    @Column(name = "costo_cotizar", precision = 18, scale = 6)
    private Double costoCotizacion;

    /** Fecha de la ultima compra que fijo el costo (o del costo inicial heredado). */
    @Column(name = "fecha_costo_cotizacion")
    private LocalDateTime fechaCostoCotizacion;

    /** COMPRAS cuando sale del kardex; INICIAL cuando conserva el costo capturado antes de su primera compra;
     *  MANUAL cuando se capturo como precio de la ultima compra hasta que se reciba una compra real. */
    @Column(name = "origen_costo_cotizacion", length = 20)
    private String origenCostoCotizacion;

    @Convert(converter = CostoDecimalConverter.class)
    @Column(name = "costo_promedio_compras", precision = 18, scale = 6)
    private Double costoPromedioCompras;

    @Convert(converter = CostoDecimalConverter.class)
    @Column(name = "costo_ultima_compra", precision = 18, scale = 6)
    private Double costoUltimaCompra;

    @Column(nullable = false)
    @Builder.Default
    private boolean conjunto = false;

    @OneToMany(mappedBy = "conjunto", cascade = CascadeType.ALL, orphanRemoval = true)
    @Builder.Default
    @JsonIgnore
    private List<ComponenteInsumoModel> componentes = new ArrayList<>();

    /** Mano de obra propia de un complemento fabricado (asiento, respaldo, paleta...). */
    @OneToMany(mappedBy = "conjunto", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("orden ASC, id ASC")
    @Builder.Default
    @JsonIgnore
    private List<OperacionConjuntoModel> operacionesConjunto = new ArrayList<>();

    // Los conjuntos mantienen referencias al despiece vigente, nunca copias del costo.
    // Costo del complemento por pieza = materiales + mano de obra propia.
    public Double getCostoCotizacion() {
        if (!conjunto) return costoCotizacion;
        Double materiales = getCostoMaterialesConjunto();
        if (materiales == null) return null;
        return materiales + getCostoManoObraConjunto();
    }

    /** Suma de materiales por pieza; null si algun material no tiene costo. */
    public Double getCostoMaterialesConjunto() {
        if (!conjunto) return costoCotizacion;
        double total = 0;
        for (var componente : componentes) {
            Double costo = componente.getInsumo().getCostoCotizacion();
            if (costo == null || costo <= 0) return null;
            total += componente.getCantidad() * costo;
        }
        return total;
    }

    public double getCostoManoObraConjunto() {
        if (!conjunto || operacionesConjunto == null) return 0.0;
        return operacionesConjunto.stream().mapToDouble(OperacionConjuntoModel::getImporte).sum();
    }

    /** Minutos de mano de obra por pieza; sirven de base para el CIF del producto. */
    public double getMinutosManoObraConjunto() {
        if (!conjunto || operacionesConjunto == null) return 0.0;
        return operacionesConjunto.stream().mapToDouble(OperacionConjuntoModel::getMinutosTotales).sum();
    }

    public LocalDateTime getFechaCostoCotizacion() {
        if (!conjunto) return fechaCostoCotizacion;
        LocalDateTime masAntigua = null;
        for (var componente : componentes) {
            LocalDateTime fecha = componente.getInsumo().getFechaCostoCotizacion();
            if (fecha == null) return null;
            if (masAntigua == null || fecha.isBefore(masAntigua)) masAntigua = fecha;
        }
        return masAntigua;
    }

    /** Lo fija la regla de {@link CostoCotizacionCalculo}, salvo que un costo manual sea mas reciente que la ultima compra. */
    public void aplicarCostoCalculado(CostoCotizacionCalculo.Resultado resultado) {
        if (conjunto || resultado == null) return;
        if (CostoCotizacionCalculo.ORIGEN_MANUAL.equals(origenCostoCotizacion)
                && fechaCostoCotizacion != null
                && (resultado.fechaUltimaCompra() == null || !resultado.fechaUltimaCompra().isAfter(fechaCostoCotizacion))) {
            return;
        }
        costoCotizacion = resultado.costo();
        costoPromedioCompras = resultado.promedio();
        costoUltimaCompra = resultado.ultimoCosto();
        fechaCostoCotizacion = resultado.fechaUltimaCompra();
        origenCostoCotizacion = CostoCotizacionCalculo.ORIGEN_COMPRAS;
    }

    /** Precio capturado como ultima compra: se cotiza con el hasta que se reciba una compra posterior. */
    public void aplicarCostoManual(double costo, LocalDateTime ahora) {
        if (conjunto) throw new com.mobilesco.mobilesco_back.modules.shared.application.exceptions.ValidationException(
                "El costo de un conjunto se calcula desde su despiece");
        if (!Double.isFinite(costo) || costo <= 0) throw new com.mobilesco.mobilesco_back.modules.shared.application.exceptions.ValidationException(
                "El costo debe ser mayor a 0");
        costoCotizacion = costo;
        costoUltimaCompra = costo;
        fechaCostoCotizacion = ahora;
        origenCostoCotizacion = CostoCotizacionCalculo.ORIGEN_MANUAL;
    }

    public void exigirInsumoDirecto() {
        if (conjunto) throw new com.mobilesco.mobilesco_back.modules.shared.application.exceptions.ValidationException(
                "Los conjuntos no tienen existencias propias; utiliza los insumos de su despiece");
    }

    @Column(name = "tipo_insumo", length = 80)
    private String tipoInsumo;


    // Unidad de Medida
    @ManyToOne
    @JoinColumn(name = "unidad_medida_id", nullable = false, 
                foreignKey = @ForeignKey(name = "fk_insumo_unidad_medida"))
    private UnidadMedidaModel unidadMedida;  

    // Stock (siempre en unidad de consumo)
    @Column(name = "stock_actual", nullable = false)
    @Builder.Default
    private Double stockActual = 0.0;

    /** Existencia comprometida con ordenes de produccion liberadas. */
    @Column(name = "stock_apartado", nullable = false)
    @Builder.Default
    private Double stockApartado = 0.0;

    @Column(name = "stock_minimo")
    private Double stockMinimo;

    // Estado
    @Column(nullable = false)
    @Builder.Default
    private Boolean activo = true;

    @Column(name = "fecha_registro", nullable = false, updatable = false)
    private LocalDateTime fechaRegistro;

    @Column(name = "fecha_actualizacion", nullable = false)
    private LocalDateTime fechaActualizacion;

    @Version
    private Long version;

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
