package com.mobilesco.mobilesco_back.modules.cfdi;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.util.List;

/** Genera CFDI 4.0 de prueba con timbre, impuestos de IVA 16% y conceptos configurables. */
public final class CfdiXmlFixtures {

    private CfdiXmlFixtures() {}

    public record Linea(String noIdentificacion, String descripcion, String cantidad, String claveUnidad, String valorUnitario) {}

    public static byte[] cfdi(String uuid, String emisorRfc, String receptorRfc, List<Linea> lineas) {
        return cfdi("4.0", "I", uuid, emisorRfc, receptorRfc, lineas, true);
    }

    public static byte[] cfdi(String version, String tipo, String uuid, String emisorRfc, String receptorRfc,
            List<Linea> lineas, boolean timbrado) {
        StringBuilder conceptos = new StringBuilder();
        BigDecimal subtotal = BigDecimal.ZERO;
        BigDecimal iva = BigDecimal.ZERO;
        for (Linea linea : lineas) {
            BigDecimal importe = new BigDecimal(linea.cantidad()).multiply(new BigDecimal(linea.valorUnitario()))
                    .setScale(2, RoundingMode.HALF_UP);
            BigDecimal impuesto = importe.multiply(new BigDecimal("0.16")).setScale(2, RoundingMode.HALF_UP);
            subtotal = subtotal.add(importe);
            iva = iva.add(impuesto);
            conceptos.append("<cfdi:Concepto ClaveProdServ=\"31161500\"")
                    .append(linea.noIdentificacion() == null ? "" : " NoIdentificacion=\"" + linea.noIdentificacion() + "\"")
                    .append(" Cantidad=\"").append(linea.cantidad()).append("\" ClaveUnidad=\"").append(linea.claveUnidad())
                    .append("\" Unidad=\"Unidad\" Descripcion=\"").append(linea.descripcion())
                    .append("\" ValorUnitario=\"").append(linea.valorUnitario()).append("\" Importe=\"").append(importe.toPlainString())
                    .append("\" ObjetoImp=\"02\"><cfdi:Impuestos><cfdi:Traslados><cfdi:Traslado Base=\"").append(importe.toPlainString())
                    .append("\" Impuesto=\"002\" TipoFactor=\"Tasa\" TasaOCuota=\"0.160000\" Importe=\"").append(impuesto.toPlainString())
                    .append("\"/></cfdi:Traslados></cfdi:Impuestos></cfdi:Concepto>");
        }
        BigDecimal total = subtotal.add(iva);
        String timbre = timbrado
                ? "<cfdi:Complemento><tfd:TimbreFiscalDigital xmlns:tfd=\"http://www.sat.gob.mx/TimbreFiscalDigital\" Version=\"1.1\" UUID=\""
                        + uuid + "\" FechaTimbrado=\"2026-11-20T10:05:00\" RfcProvCertif=\"SAT970701NN3\" SelloCFD=\"x\" NoCertificadoSAT=\"1\" SelloSAT=\"x\"/></cfdi:Complemento>"
                : "";
        String ns = "4.0".equals(version) ? "http://www.sat.gob.mx/cfd/4" : "http://www.sat.gob.mx/cfd/3";
        String xml = "<?xml version=\"1.0\" encoding=\"UTF-8\"?>"
                + "<cfdi:Comprobante xmlns:cfdi=\"" + ns + "\" Version=\"" + version + "\" Serie=\"A\" Folio=\"123\""
                + " Fecha=\"2026-11-20T10:00:00\" FormaPago=\"03\" SubTotal=\"" + subtotal.toPlainString() + "\" Moneda=\"MXN\""
                + " Total=\"" + total.toPlainString() + "\" TipoDeComprobante=\"" + tipo + "\" Exportacion=\"01\" MetodoPago=\"PUE\""
                + " LugarExpedicion=\"64000\">"
                + "<cfdi:Emisor Rfc=\"" + emisorRfc + "\" Nombre=\"PROVEEDOR DE PRUEBA\" RegimenFiscal=\"601\"/>"
                + "<cfdi:Receptor Rfc=\"" + receptorRfc + "\" Nombre=\"MOBILESCO\" DomicilioFiscalReceptor=\"64000\" RegimenFiscalReceptor=\"601\" UsoCFDI=\"G01\"/>"
                + "<cfdi:Conceptos>" + conceptos + "</cfdi:Conceptos>"
                + "<cfdi:Impuestos TotalImpuestosTrasladados=\"" + iva.toPlainString() + "\"><cfdi:Traslados><cfdi:Traslado Base=\""
                + subtotal.toPlainString() + "\" Impuesto=\"002\" TipoFactor=\"Tasa\" TasaOCuota=\"0.160000\" Importe=\"" + iva.toPlainString()
                + "\"/></cfdi:Traslados></cfdi:Impuestos>"
                + timbre
                + "</cfdi:Comprobante>";
        return xml.getBytes(StandardCharsets.UTF_8);
    }
}
