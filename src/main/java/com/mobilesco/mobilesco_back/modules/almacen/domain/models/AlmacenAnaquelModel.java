package com.mobilesco.mobilesco_back.modules.almacen.domain.models;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** Lugar de un anaquel en el mapa del almacen: su pared o pasillo y su orden. */
@Entity
@Getter
@NoArgsConstructor
@AllArgsConstructor
@Table(name = "almacen_anaquel")
public class AlmacenAnaquelModel {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "almacen_id", nullable = false)
    private Long almacenId;

    @Column(nullable = false)
    private Integer posicion;

    @Column(nullable = false)
    private String anaquel;

    @Column(length = 60)
    private String zona;
}
