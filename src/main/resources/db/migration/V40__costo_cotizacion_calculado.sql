-- El costo de cotización del insumo ya no se captura: se calcula con sus entradas por compra
-- del kardex (unidad de consumo). Regla: promedio ponderado de las compras de los últimos
-- 12 meses (si no hay, de todas); si ese promedio es menor que la última compra, se usa la última.
-- Los insumos sin compras conservan su costo actual como costo INICIAL hasta su primera compra.
-- Los costos manuales por insumo en plantillas y productos (costo_unitario_inicial) dejan de usarse.

ALTER TABLE insumo ADD COLUMN origen_costo_cotizacion VARCHAR(20) NULL;
ALTER TABLE insumo ADD COLUMN costo_promedio_compras DECIMAL(18,6) NULL;
ALTER TABLE insumo ADD COLUMN costo_ultima_compra DECIMAL(18,6) NULL;

-- Insumos sin costo propio que sí tenían costo manual en productos o plantillas: se conserva el mayor.
UPDATE insumo
SET costo_cotizar = (
        SELECT MAX(pi.costo_unitario_inicial) FROM producto_insumo pi
        WHERE pi.insumo_id = insumo.id AND pi.costo_unitario_inicial > 0),
    fecha_costo_cotizacion = CURRENT_TIMESTAMP
WHERE conjunto = FALSE
  AND (costo_cotizar IS NULL OR costo_cotizar <= 0)
  AND EXISTS (SELECT 1 FROM producto_insumo pi
              WHERE pi.insumo_id = insumo.id AND pi.costo_unitario_inicial > 0);

UPDATE insumo
SET costo_cotizar = (
        SELECT MAX(ni.costo_unitario_inicial) FROM nivel_insumo ni
        WHERE ni.insumo_id = insumo.id AND ni.costo_unitario_inicial > 0),
    fecha_costo_cotizacion = CURRENT_TIMESTAMP
WHERE conjunto = FALSE
  AND (costo_cotizar IS NULL OR costo_cotizar <= 0)
  AND EXISTS (SELECT 1 FROM nivel_insumo ni
              WHERE ni.insumo_id = insumo.id AND ni.costo_unitario_inicial > 0);

UPDATE insumo SET origen_costo_cotizacion = 'INICIAL'
WHERE conjunto = FALSE AND costo_cotizar > 0;

UPDATE insumo SET costo_cotizar = NULL, fecha_costo_cotizacion = NULL
WHERE conjunto = FALSE AND costo_cotizar IS NOT NULL AND costo_cotizar <= 0;

-- Insumos con compras: promedio ponderado y última compra.
UPDATE insumo
SET costo_ultima_compra = (
        SELECT k.costo_unitario FROM kardex k
        WHERE k.insumo_id = insumo.id AND k.tipo = 'ENTRADA' AND k.concepto = 'COMPRA'
          AND k.cantidad > 0 AND k.costo_unitario > 0
        ORDER BY k.fecha DESC, k.id DESC
        LIMIT 1),
    fecha_costo_cotizacion = (
        SELECT MAX(k.fecha) FROM kardex k
        WHERE k.insumo_id = insumo.id AND k.tipo = 'ENTRADA' AND k.concepto = 'COMPRA'
          AND k.cantidad > 0 AND k.costo_unitario > 0),
    costo_promedio_compras = ROUND(COALESCE(
        (SELECT SUM(k.cantidad * k.costo_unitario) / SUM(k.cantidad) FROM kardex k
         WHERE k.insumo_id = insumo.id AND k.tipo = 'ENTRADA' AND k.concepto = 'COMPRA'
           AND k.cantidad > 0 AND k.costo_unitario > 0
           AND k.fecha >= CURRENT_TIMESTAMP - INTERVAL '12' MONTH),
        (SELECT SUM(k.cantidad * k.costo_unitario) / SUM(k.cantidad) FROM kardex k
         WHERE k.insumo_id = insumo.id AND k.tipo = 'ENTRADA' AND k.concepto = 'COMPRA'
           AND k.cantidad > 0 AND k.costo_unitario > 0)), 6),
    origen_costo_cotizacion = 'COMPRAS'
WHERE conjunto = FALSE
  AND EXISTS (SELECT 1 FROM kardex k
              WHERE k.insumo_id = insumo.id AND k.tipo = 'ENTRADA' AND k.concepto = 'COMPRA'
                AND k.cantidad > 0 AND k.costo_unitario > 0);

UPDATE insumo
SET costo_cotizar = GREATEST(costo_promedio_compras, costo_ultima_compra)
WHERE origen_costo_cotizacion = 'COMPRAS';

UPDATE producto_insumo SET costo_unitario_inicial = NULL WHERE costo_unitario_inicial IS NOT NULL;
UPDATE nivel_insumo SET costo_unitario_inicial = NULL WHERE costo_unitario_inicial IS NOT NULL;
