package com.mobilesco.mobilesco_back.modules.productoterminado.infrastructure.in.api.dtos;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import lombok.Builder;
import lombok.Data;

/** Renglón del almacén de producto terminado: piezas de un producto y color con un mismo dueño, o libres. */
@Data @Builder
public class InventarioProductoTerminadoResponseDTO {
    public static final String POR_ENTREGAR = "POR_ENTREGAR";
    public static final String LIBRE = "LIBRE";

    private Long productoId;
    private String sku;
    private String nombre;
    private String color;
    private BigDecimal cantidad;
    private String estado;
    private Long clienteId;
    private String clienteNombre;
    private Long pedidoId;
    private String pedidoFolio;
    private LocalDate fechaCompromiso;
    private Long ordenId;
    private String ordenFolio;
    private LocalDateTime desde;
}
