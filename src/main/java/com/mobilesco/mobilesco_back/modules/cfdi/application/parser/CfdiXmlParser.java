package com.mobilesco.mobilesco_back.modules.cfdi.application.parser;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;

import org.springframework.stereotype.Component;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;
import org.xml.sax.SAXException;

import com.mobilesco.mobilesco_back.modules.shared.application.exceptions.ValidationException;

/**
 * Lee CFDI 4.0 timbrados. El parser rechaza DTD y entidades externas (XXE) y sólo interpreta
 * los nodos del estándar del SAT; la vigencia fiscal se valida aparte, ante el SAT.
 */
@Component
public class CfdiXmlParser {

    public static final String NS_CFDI_40 = "http://www.sat.gob.mx/cfd/4";
    public static final String NS_TFD = "http://www.sat.gob.mx/TimbreFiscalDigital";
    public static final int MAX_BYTES = 2 * 1024 * 1024;
    public static final int MAX_CONCEPTOS = 2000;

    private static final Pattern UUID = Pattern.compile(
            "^[0-9A-F]{8}-[0-9A-F]{4}-[0-9A-F]{4}-[0-9A-F]{4}-[0-9A-F]{12}$");
    private static final Pattern RFC = Pattern.compile("^[A-ZÑ&]{3,4}\\d{6}[A-Z0-9]{3}$");
    private static final BigDecimal TOLERANCIA = new BigDecimal("0.05");

    public CfdiDocumento parse(byte[] xml) {
        if (xml == null || xml.length == 0) {
            throw new ValidationException("El archivo XML está vacío");
        }
        if (xml.length > MAX_BYTES) {
            throw new ValidationException("El XML no puede superar 2 MB");
        }
        Element comprobante = leerDocumento(xml).getDocumentElement();
        if (!"Comprobante".equals(comprobante.getLocalName())) {
            throw new ValidationException("El archivo no es un CFDI: falta el nodo Comprobante");
        }
        String version = attr(comprobante, "Version");
        if (!NS_CFDI_40.equals(comprobante.getNamespaceURI()) || !"4.0".equals(version)) {
            throw new ValidationException("Sólo se aceptan CFDI versión 4.0 (versión recibida: "
                    + (version == null ? "desconocida" : version) + ")");
        }

        List<String> advertencias = new ArrayList<>();
        Element emisor = hijoUnico(comprobante, NS_CFDI_40, "Emisor", true);
        Element receptor = hijoUnico(comprobante, NS_CFDI_40, "Receptor", true);
        Element conceptosNodo = hijoUnico(comprobante, NS_CFDI_40, "Conceptos", true);
        Element impuestos = hijoUnico(comprobante, NS_CFDI_40, "Impuestos", false);
        Element timbre = buscarTimbre(comprobante);

        String uuid = requerido(timbre, "UUID", "UUID del timbre").toUpperCase(Locale.ROOT);
        if (!UUID.matcher(uuid).matches()) {
            throw new ValidationException("El UUID del timbre no tiene un formato válido");
        }
        String emisorRfc = rfc(emisor, "emisor");
        String receptorRfc = rfc(receptor, "receptor");

        List<CfdiDocumento.Concepto> conceptos = leerConceptos(conceptosNodo);
        BigDecimal subtotal = decimal(comprobante, "SubTotal", true);
        BigDecimal descuento = decimal(comprobante, "Descuento", false);
        BigDecimal total = decimal(comprobante, "Total", true);
        BigDecimal trasladados = impuestos == null ? null : decimal(impuestos, "TotalImpuestosTrasladados", false);
        BigDecimal retenidos = impuestos == null ? null : decimal(impuestos, "TotalImpuestosRetenidos", false);

        BigDecimal sumaImportes = conceptos.stream().map(CfdiDocumento.Concepto::importe)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        if (sumaImportes.subtract(subtotal).abs().compareTo(TOLERANCIA) > 0) {
            advertencias.add("La suma de importes de conceptos (" + sumaImportes.toPlainString()
                    + ") no coincide con el SubTotal (" + subtotal.toPlainString() + ")");
        }
        BigDecimal esperado = subtotal
                .subtract(nvl(descuento))
                .add(nvl(trasladados))
                .subtract(nvl(retenidos));
        if (esperado.subtract(total).abs().compareTo(TOLERANCIA) > 0) {
            advertencias.add("SubTotal - Descuento + Impuestos (" + esperado.toPlainString()
                    + ") no coincide con el Total (" + total.toPlainString() + ")");
        }

        return new CfdiDocumento(
                version,
                uuid,
                recortar(attr(comprobante, "Serie"), 25),
                recortar(attr(comprobante, "Folio"), 40),
                fecha(requerido(comprobante, "Fecha", "fecha de emisión"), "fecha de emisión"),
                attr(timbre, "FechaTimbrado") == null ? null : fecha(attr(timbre, "FechaTimbrado"), "fecha de timbrado"),
                requerido(comprobante, "TipoDeComprobante", "tipo de comprobante"),
                requerido(comprobante, "Moneda", "moneda"),
                decimal(comprobante, "TipoCambio", false),
                attr(comprobante, "FormaPago"),
                attr(comprobante, "MetodoPago"),
                subtotal,
                descuento,
                total,
                trasladados,
                retenidos,
                emisorRfc,
                recortar(attr(emisor, "Nombre"), 300),
                attr(emisor, "RegimenFiscal"),
                receptorRfc,
                recortar(attr(receptor, "Nombre"), 300),
                attr(receptor, "UsoCFDI"),
                List.copyOf(conceptos),
                List.copyOf(advertencias));
    }

    private Document leerDocumento(byte[] xml) {
        try {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setNamespaceAware(true);
            factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            factory.setFeature("http://xml.org/sax/features/external-general-entities", false);
            factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
            factory.setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false);
            factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "");
            factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "");
            factory.setXIncludeAware(false);
            factory.setExpandEntityReferences(false);
            DocumentBuilder builder = factory.newDocumentBuilder();
            builder.setErrorHandler(new org.xml.sax.helpers.DefaultHandler());
            return builder.parse(new ByteArrayInputStream(xml));
        } catch (ParserConfigurationException e) {
            throw new IllegalStateException("No se pudo configurar el lector XML", e);
        } catch (SAXException | IOException e) {
            throw new ValidationException("El archivo no es un XML bien formado o contiene declaraciones no permitidas");
        }
    }

    private List<CfdiDocumento.Concepto> leerConceptos(Element conceptosNodo) {
        List<Element> nodos = hijos(conceptosNodo, NS_CFDI_40, "Concepto");
        if (nodos.isEmpty()) {
            throw new ValidationException("El CFDI no contiene conceptos");
        }
        if (nodos.size() > MAX_CONCEPTOS) {
            throw new ValidationException("El CFDI excede el máximo de " + MAX_CONCEPTOS + " conceptos");
        }
        List<CfdiDocumento.Concepto> conceptos = new ArrayList<>();
        int linea = 1;
        for (Element concepto : nodos) {
            String contexto = "concepto " + linea;
            BigDecimal cantidad = decimal(concepto, "Cantidad", true);
            if (cantidad.signum() <= 0) {
                throw new ValidationException("La cantidad del " + contexto + " debe ser mayor a cero");
            }
            BigDecimal importe = decimal(concepto, "Importe", true);
            BigDecimal trasladados = BigDecimal.ZERO;
            BigDecimal retenidos = BigDecimal.ZERO;
            Element impuestos = hijoUnico(concepto, NS_CFDI_40, "Impuestos", false);
            if (impuestos != null) {
                Element traslados = hijoUnico(impuestos, NS_CFDI_40, "Traslados", false);
                if (traslados != null) {
                    for (Element traslado : hijos(traslados, NS_CFDI_40, "Traslado")) {
                        trasladados = trasladados.add(nvl(decimal(traslado, "Importe", false)));
                    }
                }
                Element retenciones = hijoUnico(impuestos, NS_CFDI_40, "Retenciones", false);
                if (retenciones != null) {
                    for (Element retencion : hijos(retenciones, NS_CFDI_40, "Retencion")) {
                        retenidos = retenidos.add(nvl(decimal(retencion, "Importe", false)));
                    }
                }
            }
            String noIdentificacion = attr(concepto, "NoIdentificacion");
            conceptos.add(new CfdiDocumento.Concepto(
                    linea,
                    requerido(concepto, "ClaveProdServ", "ClaveProdServ del " + contexto),
                    noIdentificacion == null ? null : recortar(noIdentificacion, 100),
                    cantidad,
                    requerido(concepto, "ClaveUnidad", "ClaveUnidad del " + contexto),
                    recortar(attr(concepto, "Unidad"), 50),
                    recortar(requerido(concepto, "Descripcion", "descripción del " + contexto), 1000),
                    decimal(concepto, "ValorUnitario", true),
                    importe,
                    decimal(concepto, "Descuento", false),
                    trasladados,
                    retenidos));
            linea++;
        }
        return conceptos;
    }

    private Element buscarTimbre(Element comprobante) {
        for (Element complemento : hijos(comprobante, NS_CFDI_40, "Complemento")) {
            List<Element> timbres = hijos(complemento, NS_TFD, "TimbreFiscalDigital");
            if (!timbres.isEmpty()) {
                return timbres.get(0);
            }
        }
        throw new ValidationException("El XML no está timbrado: falta el TimbreFiscalDigital");
    }

    private String rfc(Element nodo, String rol) {
        String rfc = requerido(nodo, "Rfc", "RFC del " + rol).toUpperCase(Locale.ROOT);
        if (!RFC.matcher(rfc).matches()) {
            throw new ValidationException("El RFC del " + rol + " no tiene un formato válido: " + rfc);
        }
        return rfc;
    }

    private static List<Element> hijos(Element padre, String ns, String nombre) {
        List<Element> resultado = new ArrayList<>();
        NodeList nodos = padre.getChildNodes();
        for (int i = 0; i < nodos.getLength(); i++) {
            Node nodo = nodos.item(i);
            if (nodo instanceof Element elemento
                    && ns.equals(elemento.getNamespaceURI())
                    && nombre.equals(elemento.getLocalName())) {
                resultado.add(elemento);
            }
        }
        return resultado;
    }

    private static Element hijoUnico(Element padre, String ns, String nombre, boolean requerido) {
        List<Element> encontrados = hijos(padre, ns, nombre);
        if (encontrados.isEmpty()) {
            if (requerido) throw new ValidationException("El CFDI no contiene el nodo " + nombre);
            return null;
        }
        if (encontrados.size() > 1) {
            throw new ValidationException("El CFDI contiene más de un nodo " + nombre);
        }
        return encontrados.get(0);
    }

    private static String attr(Element nodo, String nombre) {
        if (nodo == null || !nodo.hasAttribute(nombre)) return null;
        String valor = nodo.getAttribute(nombre).trim();
        return valor.isEmpty() ? null : valor;
    }

    private static String requerido(Element nodo, String nombre, String descripcion) {
        String valor = attr(nodo, nombre);
        if (valor == null) {
            throw new ValidationException("El CFDI no indica " + descripcion);
        }
        return valor;
    }

    private static BigDecimal decimal(Element nodo, String nombre, boolean obligatorio) {
        String valor = attr(nodo, nombre);
        if (valor == null) {
            if (obligatorio) throw new ValidationException("El CFDI no indica " + nombre + " en " + nodo.getLocalName());
            return null;
        }
        try {
            BigDecimal numero = new BigDecimal(valor);
            if (numero.signum() < 0 || numero.precision() - numero.scale() > 12) {
                throw new ValidationException("El valor de " + nombre + " está fuera de rango: " + valor);
            }
            return numero;
        } catch (NumberFormatException e) {
            throw new ValidationException("El valor de " + nombre + " no es numérico: " + valor);
        }
    }

    private static LocalDateTime fecha(String valor, String descripcion) {
        try {
            return LocalDateTime.parse(valor);
        } catch (DateTimeParseException e) {
            throw new ValidationException("La " + descripcion + " no tiene un formato válido: " + valor);
        }
    }

    private static String recortar(String valor, int max) {
        if (valor == null) return null;
        return valor.length() <= max ? valor : valor.substring(0, max);
    }

    private static BigDecimal nvl(BigDecimal valor) {
        return valor == null ? BigDecimal.ZERO : valor;
    }
}
