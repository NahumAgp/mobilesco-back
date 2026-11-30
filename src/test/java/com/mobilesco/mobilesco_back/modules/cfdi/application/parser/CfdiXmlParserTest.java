package com.mobilesco.mobilesco_back.modules.cfdi.application.parser;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.mobilesco.mobilesco_back.modules.cfdi.CfdiXmlFixtures;
import com.mobilesco.mobilesco_back.modules.cfdi.CfdiXmlFixtures.Linea;
import com.mobilesco.mobilesco_back.modules.shared.application.exceptions.ValidationException;

class CfdiXmlParserTest {

    private static final String UUID = "6F6B3A1C-1D2E-4F5A-9B8C-7D6E5F4A3B2C";
    private final CfdiXmlParser parser = new CfdiXmlParser();

    @Test
    void extraeEncabezadoConceptosEImpuestos() {
        byte[] xml = CfdiXmlFixtures.cfdi(UUID.toLowerCase(), "PRO010101AB1", "MOB010101XY2", List.of(
                new Linea("TOR-8", "Tornillo 8 x 1&quot; galvanizado", "5", "XBX", "120.50"),
                new Linea(null, "Flete local", "1", "E48", "300")));

        CfdiDocumento cfdi = parser.parse(xml);

        assertEquals(UUID, cfdi.uuid());
        assertEquals("PRO010101AB1", cfdi.emisorRfc());
        assertEquals("MOB010101XY2", cfdi.receptorRfc());
        assertEquals("I", cfdi.tipoComprobante());
        assertEquals(2, cfdi.conceptos().size());
        var tornillo = cfdi.conceptos().get(0);
        assertEquals("TOR-8", tornillo.noIdentificacion());
        assertEquals("Tornillo 8 x 1\" galvanizado", tornillo.descripcion());
        assertEquals(0, new BigDecimal("602.50").compareTo(tornillo.importe()));
        assertEquals(0, new BigDecimal("96.40").compareTo(tornillo.impuestosTrasladados()));
        assertNull(cfdi.conceptos().get(1).noIdentificacion());
        assertTrue(cfdi.advertencias().isEmpty());
    }

    @Test
    void rechazaDoctypeParaEvitarXxe() {
        String xml = "<?xml version=\"1.0\"?><!DOCTYPE x [<!ENTITY xxe SYSTEM \"file:///etc/passwd\">]>"
                + "<cfdi:Comprobante xmlns:cfdi=\"http://www.sat.gob.mx/cfd/4\" Version=\"4.0\">&xxe;</cfdi:Comprobante>";
        var error = assertThrows(ValidationException.class, () -> parser.parse(xml.getBytes(StandardCharsets.UTF_8)));
        assertTrue(error.getMessage().contains("no permitidas"));
    }

    @Test
    void rechazaVersionesDistintasA40() {
        byte[] xml = CfdiXmlFixtures.cfdi("3.3", "I", UUID, "PRO010101AB1", "MOB010101XY2",
                List.of(new Linea("A", "Algo", "1", "H87", "10")), true);
        var error = assertThrows(ValidationException.class, () -> parser.parse(xml));
        assertTrue(error.getMessage().contains("4.0"));
    }

    @Test
    void rechazaXmlSinTimbre() {
        byte[] xml = CfdiXmlFixtures.cfdi("4.0", "I", UUID, "PRO010101AB1", "MOB010101XY2",
                List.of(new Linea("A", "Algo", "1", "H87", "10")), false);
        var error = assertThrows(ValidationException.class, () -> parser.parse(xml));
        assertTrue(error.getMessage().contains("timbrado"));
    }

    @Test
    void rechazaContenidoQueNoEsXml() {
        assertThrows(ValidationException.class, () -> parser.parse("no soy xml".getBytes(StandardCharsets.UTF_8)));
        assertThrows(ValidationException.class, () -> parser.parse(new byte[0]));
    }

    @Test
    void advierteCuandoLosTotalesNoCuadran() {
        String xml = new String(CfdiXmlFixtures.cfdi(UUID, "PRO010101AB1", "MOB010101XY2",
                List.of(new Linea("A", "Algo", "1", "H87", "10"))), StandardCharsets.UTF_8)
                .replace("Total=\"11.60\"", "Total=\"99.00\"");
        CfdiDocumento cfdi = parser.parse(xml.getBytes(StandardCharsets.UTF_8));
        assertEquals(1, cfdi.advertencias().size());
    }
}
