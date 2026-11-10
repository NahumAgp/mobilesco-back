package com.mobilesco.mobilesco_back.modules.compra.domain.models;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Lob;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

@Entity
@Table(name = "comprobante_compra")
@Getter
@Setter
public class ComprobanteCompraModel {
    @Id
    @Column(length = 36)
    private String id;

    @Column(nullable = false, length = 150)
    private String usuario;

    @Column(nullable = false, length = 128)
    private String nombre;

    @Column(nullable = false, length = 40)
    private String tipo;

    @Lob
    @Column(nullable = false, columnDefinition = "LONGBLOB")
    private byte[] contenido;

    @Column(name = "fecha_carga", nullable = false)
    private LocalDateTime fechaCarga;

    @Column(name = "compra_id")
    private Long compraId;
}
