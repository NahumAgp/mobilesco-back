package com.mobilesco.mobilesco_back.modules.shared.domain;

import java.util.Locale;

/** Color de la estructura metálica de un mueble: se captura en la venta y separa el producto terminado. */
public final class ColorEstructura {
    public static final String PREDETERMINADO = "NEGRO";
    /** Existencias anteriores a la separación por color, pendientes de repartir con un ajuste. */
    public static final String SIN_COLOR = "SIN COLOR";

    private ColorEstructura() {}

    /** Mayúsculas, sin espacios sobrantes; vacío se vuelve el color predeterminado. */
    public static String normalizar(String color) {
        if (color == null) return PREDETERMINADO;
        String limpio = color.trim().replaceAll("\\s+", " ").toUpperCase(Locale.ROOT);
        if (limpio.isEmpty()) return PREDETERMINADO;
        return limpio.length() > 60 ? limpio.substring(0, 60) : limpio;
    }
}
