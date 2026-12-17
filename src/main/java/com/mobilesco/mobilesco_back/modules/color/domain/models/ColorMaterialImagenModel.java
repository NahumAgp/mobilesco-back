/*
 * PATH (direccion): mobilesco-back/src/main/java/com/mobilesco/mobilesco_back/modules/color/domain/models/ColorMaterialImagenModel.java
 * AUTOR: Nahum Aguilar
 * NOMBRE DE LA CLASE: ColorMaterialImagenModel
 * CONTEXTO: Foto de un color en un material (BLANCO en formaica, panelart, polipropileno...).
 * NOTAS: Una por color y material; la variante con ese material y color la muestra en lugar del hex.
 */
package com.mobilesco.mobilesco_back.modules.color.domain.models;

import java.time.LocalDateTime;

import com.mobilesco.mobilesco_back.modules.material.domain.models.MaterialModel;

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
@Table(name = "color_material_imagen")
public class ColorMaterialImagenModel {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "color_id", nullable = false)
    private ColorModel color;

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "material_id", nullable = false)
    private MaterialModel material;

    @Column(name = "url_imagen", nullable = false, length = 500)
    private String urlImagen;

    @Column(name = "created_at")
    private LocalDateTime createdAt;

    @PrePersist
    protected void onCreate() {
        createdAt = LocalDateTime.now();
    }
}
