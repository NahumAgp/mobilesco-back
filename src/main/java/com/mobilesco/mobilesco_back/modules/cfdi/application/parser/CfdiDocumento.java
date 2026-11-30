package com.mobilesco.mobilesco_back.modules.cfdi.application.parser;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/** Datos extraídos de un CFDI 4.0 timbrado. Es inmutable y no depende de JPA. */
public record CfdiDocumento(
        String version,
        String uuid,
        String serie,
        String folio,
        LocalDateTime fecha,
        LocalDateTime fechaTimbrado,
        String tipoComprobante,
        String moneda,
        BigDecimal tipoCambio,
        String formaPago,
        String metodoPago,
        BigDecimal subtotal,
        BigDecimal descuento,
        BigDecimal total,
        BigDecimal totalImpuestosTrasladados,
        BigDecimal totalImpuestosRetenidos,
        String emisorRfc,
        String emisorNombre,
        String emisorRegimen,
        String receptorRfc,
        String receptorNombre,
        String receptorUsoCfdi,
        List<Concepto> conceptos,
        List<String> advertencias) {

    public record Concepto(
            int numeroLinea,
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
            BigDecimal impuestosRetenidos) {}
}
