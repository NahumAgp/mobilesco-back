
/*
 * PATH (direccion): mobilesco-back/src/main/java/com/mobilesco/mobilesco_back/modules/color/domain/models/ColorModel.java
 * AUTOR: Nahum Aguilar
 * NOMBRE DE LA CLASE: ColorModel
 * CONTEXTO: Entidad JPA del modulo Color para catalogo de colores.
 * NOTAS: Conservar reglas de unicidad para codigo y nombre.
 */
package com.mobilesco.mobilesco_back.modules.color.domain.models;

import java.time.LocalDateTime;
import java.util.LinkedHashSet;
import java.util.Objects;
import java.util.Set;

import org.hibernate.annotations.BatchSize;
import org.hibernate.annotations.Fetch;
import org.hibernate.annotations.FetchMode;

import com.fasterxml.jackson.annotation.JsonIgnore;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

@Entity
@Getter
@Setter
@Table(name = "colores")
public class ColorModel {
    
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(unique = true, nullable = false, length = 10)
    private String codigo;

    @Column(unique = true, nullable = false, length = 30)
    private String nombre;

    @Column(length = 255)
    private String descripcion;
    
    @Column(length = 7)
    private String hex;

    /** Foto del color (tela, chapa, textura). Si existe, se muestra en lugar del hex. */
    @Column(name = "url_imagen", length = 500)
    private String urlImagen;
    
    /** Fotos del color por material. Pocas por color: se cargan siempre, en lotes, sin join. */
    @JsonIgnore
    @OneToMany(mappedBy = "color", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.EAGER)
    @Fetch(FetchMode.SELECT)
    @BatchSize(size = 100)
    private Set<ColorMaterialImagenModel> imagenesPorMaterial = new LinkedHashSet<>();

    @Column(name = "activo")
    private Boolean activo = true;
    
    @Column(name = "created_at")
    private LocalDateTime createdAt;
    
    /** Foto para una variante con este material: la del material, si no la general del color (o null: usar hex). */
    public String imagenPara(Long materialId) {
        if (materialId != null && imagenesPorMaterial != null) {
            for (ColorMaterialImagenModel imagen : imagenesPorMaterial) {
                if (imagen.getMaterial() != null && Objects.equals(imagen.getMaterial().getId(), materialId)) {
                    return imagen.getUrlImagen();
                }
            }
        }
        return urlImagen;
    }

    @PrePersist
    protected void onCreate() {
        createdAt = LocalDateTime.now();
    }
}
