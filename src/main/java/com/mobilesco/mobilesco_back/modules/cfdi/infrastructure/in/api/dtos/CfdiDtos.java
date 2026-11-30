package com.mobilesco.mobilesco_back.modules.cfdi.infrastructure.in.api.dtos;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Contratos de la API de facturas CFDI, conciliación y equivalencias. */
public final class CfdiDtos {

    private CfdiDtos() {}

    public record ResultadoImportacion(
            String nombreArchivo,
            boolean exito,
            boolean duplicada,
            Long facturaId,
            String uuid,
            String emisorRfc,
            String emisorNombre,
            BigDecimal total,
            String estado,
            int conceptos,
            int conceptosConciliados,
            String mensaje,
            List<String> advertencias) {

        public static ResultadoImportacion error(String nombreArchivo, String mensaje) {
            return new ResultadoImportacion(nombreArchivo, false, false, null, null, null, null, null, null,
                    0, 0, mensaje, List.of());
        }
    }

    public record FacturaResumen(
            Long id,
            String uuid,
            String serie,
            String folio,
            LocalDateTime fechaEmision,
            String emisorRfc,
            String emisorNombre,
            Long proveedorId,
            String proveedorNombre,
            BigDecimal total,
            String moneda,
            String estado,
            String estadoSat,
            CompraVinculada compra,
            LocalDateTime fechaImportacion,
            String importadoPor) {}

    public record FacturaDetalle(
            FacturaResumen resumen,
            String receptorRfc,
            String receptorNombre,
            String receptorUsoCfdi,
            String tipoComprobante,
            String formaPago,
            String metodoPago,
            BigDecimal tipoCambio,
            BigDecimal subtotal,
            BigDecimal descuento,
            BigDecimal totalImpuestosTrasladados,
            BigDecimal totalImpuestosRetenidos,
            LocalDateTime fechaTimbrado,
            LocalDateTime fechaEstadoSat,
            String nombreArchivo,
            List<Concepto> conceptos,
            List<Evento> eventos,
            List<CompraVinculada> ordenesAbiertas) {}

    public record CompraVinculada(
            Long id,
            String folio,
            String estado,
            LocalDate fechaCompra,
            Double total) {}

    public record Concepto(
            Long id,
            Integer numeroLinea,
            String claveProdServ,
            String noIdentificacion,
            BigDecimal cantidad,
            String claveUnidad,
            String unidad,
            String descripcion,
            BigDecimal valorUnitario,
            BigDecimal importe,
            BigDecimal descuento,
            BigDecimal impuestosTrasladados,
            String estadoConciliacion,
            String origenSugerencia,
            BigDecimal puntajeSugerencia,
            Long insumoId,
            String insumoCodigo,
            String insumoNombre,
            String unidadConsumoSimbolo,
            Long unidadCompraId,
            String unidadCompraSimbolo,
            BigDecimal factorConversion,
            BigDecimal cantidadUnidadConsumo,
            Long equivalenciaId,
            Long detalleCompraId,
            String conciliadoPor,
            LocalDateTime fechaConciliacion) {}

    public record Evento(Long id, String tipo, String detalle, String usuario, LocalDateTime fecha) {}

    public record AsignarProveedorRequest(@NotNull Long proveedorId) {}

    public record SugerirRequest(Long compraId) {}

    public record ConciliarConceptoRequest(
            @NotBlank String accion,
            Long insumoId,
            Long unidadCompraId,
            BigDecimal factorConversion,
            Boolean guardarEquivalencia) {}

    public record GenerarCompraRequest(
            @NotBlank String metodoPago,
            @Size(max = 300) String observaciones) {}

    public record VincularCompraRequest(@NotNull Long compraId) {}

    public record EstadoSatRequest(@NotBlank String estado, @Size(max = 500) String motivo) {}

    public record ResultadoCompra(
            Long facturaId,
            CompraVinculada compra,
            int partidas,
            List<String> diferencias) {}

    public record Equivalencia(
            Long id,
            Long proveedorId,
            String proveedorNombre,
            Long insumoId,
            String insumoCodigo,
            String insumoNombre,
            Long unidadCompraId,
            String unidadCompraSimbolo,
            BigDecimal factorConversion,
            String codigoExterno,
            String claveProdServ,
            String claveUnidad,
            String descripcionExterna,
            String estado,
            String aprobadoPor,
            LocalDateTime fechaAprobacion,
            String desactivadoPor,
            LocalDateTime fechaDesactivacion,
            Long reemplazadaPorId) {}
}
