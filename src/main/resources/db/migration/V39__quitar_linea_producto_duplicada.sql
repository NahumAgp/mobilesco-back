-- La clasificación de un producto se toma de su modelo (modelo -> familia -> línea, tabla `lineas`).
-- `linea_producto` y `producto.linea_id` eran un segundo catálogo de líneas que ya no se capturaba.
ALTER TABLE producto DROP FOREIGN KEY fk_producto_linea;
ALTER TABLE producto DROP COLUMN linea_id;
DROP TABLE linea_producto;
