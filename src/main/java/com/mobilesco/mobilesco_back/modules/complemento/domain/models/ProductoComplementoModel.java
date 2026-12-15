package com.mobilesco.mobilesco_back.modules.complemento.domain.models;

import com.mobilesco.mobilesco_back.modules.color.domain.models.ColorModel;
import com.mobilesco.mobilesco_back.modules.producto.domain.models.ProductoModel;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Complemento que lleva un producto: uno por tipo, con su modelo y su color. */
@Entity
@Table(name = "producto_complemento")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ProductoComplementoModel {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "producto_id", nullable = false)
    private ProductoModel producto;

    @ManyToOne(optional = false)
    @JoinColumn(name = "tipo_id", nullable = false)
    private ComplementoTipoModel tipo;

    @ManyToOne(optional = false)
    @JoinColumn(name = "complemento_modelo_id", nullable = false)
    private ComplementoModeloModel modelo;

    @ManyToOne(optional = false)
    @JoinColumn(name = "color_id", nullable = false)
    private ColorModel color;
}
