/*
 * PATH (direccion): mobilesco-back/src/main/java/com/mobilesco/mobilesco_back/modules/color/domain/models/ColorVersionModel.java
 * AUTOR: Nahum Aguilar
 * NOMBRE DE LA CLASE: ColorVersionModel
 * CONTEXTO: Versión de un color con su foto: BLANCO "FORMAICA", BLANCO "Tela lisa"...
 * NOTAS: El nombre es libre (solo identifica la foto), no un material del catálogo. Uno por nombre y color.
 */
package com.mobilesco.mobilesco_back.modules.color.domain.models;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

@Entity
@Getter
@Setter
@Table(name = "color_version")
public class ColorVersionModel {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "color_id", nullable = false)
    private ColorModel color;

    @Column(name = "nombre", nullable = false, length = 120)
    private String nombre;

    @Column(name = "url_imagen", nullable = false, length = 500)
    private String urlImagen;

    @Column(name = "created_at")
    private LocalDateTime createdAt;

    @PrePersist
    protected void onCreate() {
        createdAt = LocalDateTime.now();
    }
}
