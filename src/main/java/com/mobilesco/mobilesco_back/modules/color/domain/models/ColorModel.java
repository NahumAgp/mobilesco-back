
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
import java.util.Set;

import org.hibernate.annotations.BatchSize;
import org.hibernate.annotations.Fetch;
import org.hibernate.annotations.FetchMode;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.mobilesco.mobilesco_back.modules.material.domain.models.MaterialModel;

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
    
    /** Materiales a los que pertenece el color, cada uno con su foto o sólido. Se cargan siempre, en lotes. */
    @JsonIgnore
    @OneToMany(mappedBy = "color", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.EAGER)
    @Fetch(FetchMode.SELECT)
    @BatchSize(size = 100)
    private Set<ColorMaterialModel> materiales = new LinkedHashSet<>();

    @Column(name = "activo")
    private Boolean activo = true;
    
    @Column(name = "created_at")
    private LocalDateTime createdAt;
    
    /** El color en ese material, o null si no pertenece a él. */
    public ColorMaterialModel enMaterial(Long materialId) {
        if (materialId == null || materiales == null) return null;
        for (ColorMaterialModel liga : materiales) {
            if (liga.getMaterial() != null && materialId.equals(liga.getMaterial().getId())) {
                return liga;
            }
        }
        return null;
    }

    /** Liga el color al material (sin foto: sólido) si aún no pertenece a él; devuelve la liga. */
    public ColorMaterialModel ligar(MaterialModel material) {
        ColorMaterialModel liga = enMaterial(material.getId());
        if (liga == null) {
            liga = new ColorMaterialModel();
            liga.setColor(this);
            liga.setMaterial(material);
            materiales.add(liga);
        }
        return liga;
    }

    /** Foto del color en ese material; null: color sólido (se usa el hex). */
    public String imagenPara(Long materialId) {
        ColorMaterialModel liga = enMaterial(materialId);
        return liga != null ? liga.getUrlImagen() : null;
    }

    @PrePersist
    protected void onCreate() {
        createdAt = LocalDateTime.now();
    }
}
