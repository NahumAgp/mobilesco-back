-- Quitar subfamilias: los modelos quedan directo en su familia (Línea > Familia > Modelo).
-- Los SKU ya emitidos llevan la letra de la subfamilia (p. ej. EPSCP-01-P-NE). Se guarda en el modelo para
-- reconocerlos como correctos y conservar esa letra al regenerarlos; los productos nuevos salen sin ella.
-- La tabla subfamilias y la columna subfamilia_id se conservan sin uso por si hay que consultarlas.

ALTER TABLE productos_base ADD COLUMN sku_subfamilia_anterior VARCHAR(10) NULL;

UPDATE productos_base
SET sku_subfamilia_anterior = (SELECT s.codigo FROM subfamilias s WHERE s.id = productos_base.subfamilia_id)
WHERE subfamilia_id IS NOT NULL;

UPDATE productos_base SET subfamilia_id = NULL WHERE subfamilia_id IS NOT NULL;

UPDATE subfamilias SET activo = FALSE;
