package com.mobilesco.mobilesco_back.modules.pedidoventa.domain.models;

import java.time.LocalDateTime;

import jakarta.persistence.*;
import lombok.*;

/** Configuración de un formato membretado: el folio que sigue y el acomodo de sus campos. */
@Entity
@Table(name = "formato_membretado")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class FormatoMembretadoModel {
    @Id @Enumerated(EnumType.STRING) @Column(length = 30)
    private TipoHojaVenta tipo;
    @Column(name = "folio_siguiente", length = 30)
    private String folioSiguiente;
    /** JSON que arma y lee el editor del front; vacío usa las medidas del Excel. */
    @Column(columnDefinition = "LONGTEXT")
    private String diseno;
    @Column(name = "actualizado_por", length = 150)
    private String actualizadoPor;
    @Column(name = "fecha_actualizacion")
    private LocalDateTime fechaActualizacion;
}
