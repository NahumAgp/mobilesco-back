package com.mobilesco.mobilesco_back.modules.cfdi.domain.models;

import java.util.Set;

/** Estados de proceso de facturas, conceptos y equivalencias del módulo CFDI. */
public final class EstadosCfdi {

    private EstadosCfdi() {}

    // Factura: estado del procesamiento interno.
    public static final String FACTURA_PENDIENTE_PROVEEDOR = "PENDIENTE_PROVEEDOR";
    public static final String FACTURA_PENDIENTE_CONCILIACION = "PENDIENTE_CONCILIACION";
    public static final String FACTURA_CONCILIADA = "CONCILIADA";
    public static final String FACTURA_COMPRA_GENERADA = "COMPRA_GENERADA";
    public static final String FACTURA_VINCULADA_ORDEN = "VINCULADA_ORDEN";

    public static final Set<String> FACTURA_CERRADA = Set.of(FACTURA_COMPRA_GENERADA, FACTURA_VINCULADA_ORDEN);

    // Factura: estado fiscal ante el SAT.
    public static final String SAT_NO_VERIFICADO = "NO_VERIFICADO";
    public static final String SAT_VIGENTE = "VIGENTE";
    public static final String SAT_CANCELADO = "CANCELADO";

    // Concepto: estado de la conciliación con el catálogo interno.
    public static final String CONCEPTO_PENDIENTE = "PENDIENTE";
    public static final String CONCEPTO_SUGERIDO = "SUGERIDO";
    public static final String CONCEPTO_CONFIRMADO = "CONFIRMADO";
    public static final String CONCEPTO_IGNORADO = "IGNORADO";

    // Concepto: de dónde salió la sugerencia.
    public static final String ORIGEN_EQUIVALENCIA = "EQUIVALENCIA";
    public static final String ORIGEN_ORDEN_COMPRA = "ORDEN_COMPRA";
    public static final String ORIGEN_DESCRIPCION = "DESCRIPCION";
    public static final String ORIGEN_MANUAL = "MANUAL";

    // Equivalencia proveedor -> insumo.
    public static final String EQUIVALENCIA_ACTIVA = "ACTIVA";
    public static final String EQUIVALENCIA_REEMPLAZADA = "REEMPLAZADA";
    public static final String EQUIVALENCIA_INACTIVA = "INACTIVA";

    // Eventos de auditoría de la factura.
    public static final String EVENTO_IMPORTADA = "IMPORTADA";
    public static final String EVENTO_REIMPORTACION = "REIMPORTACION_IGNORADA";
    public static final String EVENTO_ADVERTENCIA = "ADVERTENCIA";
    public static final String EVENTO_PROVEEDOR = "PROVEEDOR_ASIGNADO";
    public static final String EVENTO_SUGERENCIAS = "SUGERENCIAS_CALCULADAS";
    public static final String EVENTO_CONCEPTO = "CONCEPTO_CONCILIADO";
    public static final String EVENTO_EQUIVALENCIA = "EQUIVALENCIA_GUARDADA";
    public static final String EVENTO_COMPRA = "COMPRA_GENERADA";
    public static final String EVENTO_VINCULO = "ORDEN_VINCULADA";
    public static final String EVENTO_ESTADO_SAT = "ESTADO_SAT";
}
