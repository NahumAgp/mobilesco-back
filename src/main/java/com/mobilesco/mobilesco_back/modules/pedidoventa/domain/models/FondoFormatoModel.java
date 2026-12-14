package com.mobilesco.mobilesco_back.modules.pedidoventa.domain.models;

import java.time.LocalDateTime;

import jakarta.persistence.*;
import lombok.*;

/** Escaneo de la hoja membretada que se usa de guía para acomodar los campos. */
@Entity
@Table(name = "formato_membretado_fondo")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class FondoFormatoModel {
    @Id @Enumerated(EnumType.STRING) @Column(length = 30)
    private TipoHojaVenta tipo;
    @Column(name = "tipo_contenido", nullable = false, length = 40)
    private String tipoContenido;
    @Lob @Column(nullable = false, columnDefinition = "LONGBLOB")
    private byte[] contenido;
    @Column(name = "actualizado_por", nullable = false, length = 150)
    private String actualizadoPor;
    @Column(name = "fecha_actualizacion", nullable = false)
    private LocalDateTime fechaActualizacion;
}
