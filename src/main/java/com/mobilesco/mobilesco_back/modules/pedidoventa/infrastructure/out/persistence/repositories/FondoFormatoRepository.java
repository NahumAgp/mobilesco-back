package com.mobilesco.mobilesco_back.modules.pedidoventa.infrastructure.out.persistence.repositories;

import java.time.LocalDateTime;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import com.mobilesco.mobilesco_back.modules.pedidoventa.domain.models.FondoFormatoModel;
import com.mobilesco.mobilesco_back.modules.pedidoventa.domain.models.TipoHojaVenta;

public interface FondoFormatoRepository extends JpaRepository<FondoFormatoModel, TipoHojaVenta> {
    record Resumen(TipoHojaVenta tipo, LocalDateTime fecha) {}

    /** Qué formatos tienen escaneo, sin leer las imágenes. */
    @Query("select new com.mobilesco.mobilesco_back.modules.pedidoventa.infrastructure.out.persistence.repositories.FondoFormatoRepository$Resumen(f.tipo, f.fechaActualizacion) from FondoFormatoModel f")
    List<Resumen> resumenes();
}
