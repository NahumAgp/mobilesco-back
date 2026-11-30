package com.mobilesco.mobilesco_back.modules.compra.application.usecases;

import java.time.LocalDate;
import java.util.List;

import com.mobilesco.mobilesco_back.modules.insumo.domain.models.InsumoModel;
import com.mobilesco.mobilesco_back.modules.proveedor.domain.models.ProveedorModel;
import com.mobilesco.mobilesco_back.modules.unidadmedida.domain.models.UnidadMedidaModel;

/** Datos para registrar una compra directa a partir de una factura CFDI conciliada. */
public record CompraDesdeFacturaCommand(
        ProveedorModel proveedor,
        String folio,
        String numeroDocumento,
        LocalDate fechaCompra,
        String metodoPago,
        double impuesto,
        String observaciones,
        List<Partida> partidas) {

    public record Partida(
            InsumoModel insumo,
            UnidadMedidaModel unidadCompra,
            double cantidad,
            double factorConversion,
            double precioUnitario,
            double subtotal,
            String observaciones) {}
}
