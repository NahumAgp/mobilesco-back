package com.mobilesco.mobilesco_back.modules.almacen.domain.models;

import java.text.Normalizer;
import java.time.LocalDate;
import java.util.Locale;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

/** Almacen fisico de insumos (Generales, Carpinteria, Herreria, Tapizado...). */
@Entity
@Getter
@Setter
@Table(name = "almacen")
public class AlmacenModel {

    /** Almacen al que se asignan los insumos que no indican uno. */
    public static final String NOMBRE_GENERALES = "generales";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 120)
    private String nombre;

    @Column(name = "nombre_normalizado", nullable = false, unique = true, length = 120)
    private String nombreNormalizado;

    @Column(length = 255)
    private String descripcion;

    @Column(nullable = false)
    private Boolean activo = true;

    @Column(name = "fecha_registro", nullable = false)
    private LocalDate fechaRegistro;

    @PrePersist
    @PreUpdate
    protected void prepararPersistencia() {
        if (nombre != null) {
            nombre = limpiarTexto(nombre);
            nombreNormalizado = normalizarNombre(nombre);
        }
        if (descripcion != null) {
            descripcion = limpiarTexto(descripcion);
        }
        if (fechaRegistro == null) {
            fechaRegistro = LocalDate.now();
        }
        if (activo == null) {
            activo = true;
        }
    }

    public static String normalizarNombre(String value) {
        if (value == null) {
            return "";
        }
        String sinAcentos = Normalizer.normalize(limpiarTexto(value), Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "");
        return sinAcentos.toLowerCase(Locale.ROOT);
    }

    private static String limpiarTexto(String value) {
        return value.trim().replaceAll("\\s+", " ");
    }
}
