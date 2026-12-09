package com.mobilesco.mobilesco_back.modules.insumo.infrastructure.in.api.dtos;

import java.util.List;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

/**
 * Conjunto o complemento fabricado. costoCotizacion = costoMateriales + costoManoObra por pieza;
 * minutosManoObra se suma al tiempo del producto para repartir el CIF.
 */
public record ConjuntoInsumoDTO(
        Long id,
        @NotBlank @Size(max = 150) String nombre,
        @Size(max = 500) String descripcion,
        @NotNull Long unidadMedidaId,
        String unidadMedida,
        Double costoCotizacion,
        Long version,
        @NotEmpty List<@NotNull @Valid Componente> componentes,
        List<@NotNull @Valid Operacion> operaciones,
        Double costoMateriales,
        Double costoManoObra,
        Double minutosManoObra,
        Boolean activo,
        Long productos,
        Long plantillas) {

    public ConjuntoInsumoDTO(Long id, String nombre, String descripcion, Long unidadMedidaId, String unidadMedida,
            Double costoCotizacion, Long version, List<Componente> componentes) {
        this(id, nombre, descripcion, unidadMedidaId, unidadMedida, costoCotizacion, version, componentes,
                List.of(), null, null, null, null, null, null);
    }

    public ConjuntoInsumoDTO(Long id, String nombre, String descripcion, Long unidadMedidaId, String unidadMedida,
            Double costoCotizacion, Long version, List<Componente> componentes, List<Operacion> operaciones,
            Double costoMateriales, Double costoManoObra, Double minutosManoObra) {
        this(id, nombre, descripcion, unidadMedidaId, unidadMedida, costoCotizacion, version, componentes,
                operaciones, costoMateriales, costoManoObra, minutosManoObra, null, null, null);
    }

    /**
     * cantidad es la cantidad efectiva por pieza. Si se envian consumo y rendimiento, el servidor la
     * calcula como consumo / rendimiento x (1 + merma%).
     */
    public record Componente(@NotNull Long insumoId, String nombre, String unidadMedida,
            @Positive Double cantidad, Double costoCotizacion,
            @Positive Double consumo, @Positive Double rendimiento, @PositiveOrZero Double mermaPorcentaje) {
        public Componente(Long insumoId, String nombre, String unidadMedida, Double cantidad, Double costoCotizacion) {
            this(insumoId, nombre, unidadMedida, cantidad, costoCotizacion, null, null, null);
        }
    }

    public record Operacion(@NotNull Long operacionId, String codigo, String nombre, String areaTrabajo,
            @NotNull @Positive Double cantidad, @PositiveOrZero Double tiempoMinutos,
            Double tiempoEstandar, Double costoMinuto, Double minutosTotales, Double importe) {}
}
