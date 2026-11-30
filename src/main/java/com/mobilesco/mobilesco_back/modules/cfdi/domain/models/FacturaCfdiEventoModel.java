package com.mobilesco.mobilesco_back.modules.cfdi.domain.models;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

/** Historial inmutable de procesamiento de una factura CFDI. */
@Entity
@Table(name = "factura_cfdi_evento")
@Getter
@Setter
public class FacturaCfdiEventoModel {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "factura_id", nullable = false)
    private Long facturaId;

    @Column(nullable = false, length = 40)
    private String tipo;

    @Column(length = 1000)
    private String detalle;

    @Column(nullable = false, length = 150)
    private String usuario;

    @Column(nullable = false)
    private LocalDateTime fecha;
}
