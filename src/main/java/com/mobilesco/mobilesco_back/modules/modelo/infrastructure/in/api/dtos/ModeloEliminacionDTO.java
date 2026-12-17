package com.mobilesco.mobilesco_back.modules.modelo.infrastructure.in.api.dtos;

/**
 * Lo que pasaría al eliminar un modelo: cuántos productos se borran con él y qué movimientos lo impiden.
 * Si tiene pedidos de venta, cotizaciones, órdenes de producción o inventario de producto terminado no se
 * puede borrar; solo se puede quitar de la lista (queda inactivo y conserva su historial).
 */
public record ModeloEliminacionDTO(
        Long modeloId,
        long productos,
        long pedidosVenta,
        long cotizaciones,
        long ordenesProduccion,
        long inventarioTerminado,
        boolean puedeEliminar) {
}
