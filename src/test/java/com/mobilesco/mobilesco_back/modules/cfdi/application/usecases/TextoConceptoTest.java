package com.mobilesco.mobilesco_back.modules.cfdi.application.usecases;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Set;

import org.junit.jupiter.api.Test;

class TextoConceptoTest {

    @Test
    void normalizaAcentosSignosYMayusculas() {
        assertEquals("tela pana azul 1 5m", TextoConcepto.normalizar("  Tela PAÑA-azul, 1.5m "));
    }

    @Test
    void tokensOmitenPalabrasVacias() {
        assertEquals(Set.of("tornillo", "galvanizado"), TextoConcepto.tokens("Tornillo de 1 pza galvanizado"));
    }

    @Test
    void claveUsaCodigoDelProveedorYPresentacion() {
        assertEquals("NI:TOR-8|U:XBX", TextoConcepto.claveBusqueda(" tor-8 ", "31161500", "Tornillo", "xbx"));
        assertNotEquals(TextoConcepto.claveBusqueda("TOR-8", "1", "x", "XBX"), TextoConcepto.claveBusqueda("TOR-8", "1", "x", "H87"));
    }

    @Test
    void claveSinNoIdentificacionDependeDeLaDescripcionNormalizada() {
        String a = TextoConcepto.claveBusqueda(null, "31161500", "Tornillo  GALVANIZADO", "H87");
        String b = TextoConcepto.claveBusqueda("", "31161500", "tornillo galvanizado", "H87");
        String c = TextoConcepto.claveBusqueda(null, "31161500", "tornillo negro", "H87");
        assertEquals(a, b);
        assertNotEquals(a, c);
        assertTrue(a.startsWith("DS:31161500:"));
    }

    @Test
    void similitudJaccard() {
        assertEquals(1.0, TextoConcepto.similitud(Set.of("a", "b"), Set.of("a", "b")));
        assertEquals(0.5, TextoConcepto.similitud(Set.of("a", "b"), Set.of("a")));
        assertEquals(0.0, TextoConcepto.similitud(Set.of(), Set.of("a")));
    }
}
