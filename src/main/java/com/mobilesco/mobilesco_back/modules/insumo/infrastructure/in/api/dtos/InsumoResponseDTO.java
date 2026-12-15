package com.mobilesco.mobilesco_back.modules.insumo.infrastructure.in.api.dtos;

import java.time.LocalDateTime;

import com.fasterxml.jackson.annotation.JsonProperty;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class InsumoResponseDTO {
    private Long id;
    private String codigo;
    private String codigoBarras;
    private String nombre;
    private String descripcion;
    private String tipoInsumo;

    private Long unidadMedidaId;
    private String unidadMedidaNombre;
    private String unidadMedidaSimbolo;

    private Double stockActual;
    private Double stockApartado;
    private Double stockDisponible;
    private Double stockMinimo;
    private Boolean activo;
    private LocalDateTime fechaRegistro;
    private LocalDateTime fechaActualizacion;

    private Long almacenId;
    private String almacenNombre;
    private String ubicacion;
    private String fila;
    private String columna;
    private Double ultimoCostoCompra;
    private Double costoPromedio;
    /** Calculado: promedio ponderado de compras (12 meses) o la ultima compra si es mayor. */
    private Double costoCotizacion;
    private LocalDateTime fechaCostoCotizacion;
    /** COMPRAS, INICIAL (costo previo conservado hasta la primera compra) o DESPIECE (conjuntos). */
    private String origenCostoCotizacion;
    private Double costoPromedioCompras;
    private Double costoUltimaCompra;
    /** Clasificacion Pareto por valor de existencia: A 80%, B 15%, C 5%. */
    private String clasificacionAbc;
    private Boolean puedeEliminar;

    @JsonProperty("costo_cotizar")
    public Double getCostoCotizar() {
        return costoCotizacion;
    }
}
