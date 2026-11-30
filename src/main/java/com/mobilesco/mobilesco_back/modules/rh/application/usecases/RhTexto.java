package com.mobilesco.mobilesco_back.modules.rh.application.usecases;

import java.util.Locale;
import java.util.function.Function;

import com.mobilesco.mobilesco_back.modules.shared.application.exceptions.ValidationException;

/** Normalización de entradas de texto compartida por los servicios de RH. */
final class RhTexto {
    private RhTexto() {}

    /** Recorta espacios y convierte el texto vacío en null. */
    static String limpio(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }

    /** Convierte un texto al enum indicado sin distinguir mayúsculas, o lanza ValidationException con el mensaje dado. */
    static <E extends Enum<E>> E aEnum(String valor, Function<String, E> valueOf, String mensaje) {
        if (valor == null || valor.isBlank()) throw new ValidationException(mensaje);
        try {
            return valueOf.apply(valor.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new ValidationException(mensaje);
        }
    }
}
