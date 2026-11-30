package com.mobilesco.mobilesco_back.modules.cfdi.application.usecases;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.text.Normalizer;
import java.util.HexFormat;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Set;

/** Normalización de textos de conceptos y construcción de la clave de equivalencia. */
public final class TextoConcepto {

    private static final Set<String> VACIAS = Set.of(
            "de", "del", "la", "las", "el", "los", "y", "e", "o", "u", "para", "con", "sin", "en", "por",
            "a", "al", "x", "pza", "pzas", "pz", "pieza", "piezas", "un", "una", "no", "num", "mod", "modelo");

    private TextoConcepto() {}

    public static String normalizar(String texto) {
        if (texto == null) return "";
        String sinAcentos = Normalizer.normalize(texto, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        return sinAcentos.toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]+", " ")
                .trim()
                .replaceAll("\\s+", " ");
    }

    public static Set<String> tokens(String texto) {
        Set<String> tokens = new LinkedHashSet<>();
        for (String token : normalizar(texto).split(" ")) {
            if (token.length() >= 2 && !VACIAS.contains(token)) {
                tokens.add(token);
            }
        }
        return tokens;
    }

    /** Coeficiente de Jaccard entre los tokens de dos textos (0 a 1). */
    public static double similitud(Set<String> a, Set<String> b) {
        if (a.isEmpty() || b.isEmpty()) return 0;
        long comunes = a.stream().filter(b::contains).count();
        return (double) comunes / (a.size() + b.size() - comunes);
    }

    /**
     * Clave con la que se busca la equivalencia de un concepto del proveedor. Usa NoIdentificacion
     * cuando el CFDI lo trae; si no, la ClaveProdServ más un hash de la descripción normalizada.
     * La ClaveUnidad forma parte de la clave para distinguir presentaciones (pieza, caja, rollo...).
     */
    public static String claveBusqueda(String noIdentificacion, String claveProdServ, String descripcion, String claveUnidad) {
        String unidad = claveUnidad == null ? "" : claveUnidad.trim().toUpperCase(Locale.ROOT);
        if (noIdentificacion != null && !noIdentificacion.isBlank()) {
            String codigo = noIdentificacion.trim().toUpperCase(Locale.ROOT);
            if (codigo.length() > 100) codigo = codigo.substring(0, 100);
            return "NI:" + codigo + "|U:" + unidad;
        }
        String clave = claveProdServ == null ? "" : claveProdServ.trim();
        return "DS:" + clave + ":" + sha256(normalizar(descripcion)).substring(0, 40) + "|U:" + unidad;
    }

    public static String sha256(String texto) {
        return sha256(texto.getBytes(StandardCharsets.UTF_8));
    }

    public static String sha256(byte[] contenido) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(contenido));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 no disponible", e);
        }
    }
}
