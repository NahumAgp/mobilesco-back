-- Versión del color que lleva el producto: de qué material es su color (BLANCO formaica,
-- BLANCO polipropileno…). No siempre coincide con el material del producto; si es NULL
-- se toma el material del producto, como antes.
ALTER TABLE producto
    ADD COLUMN color_material_id BIGINT NULL;

ALTER TABLE producto
    ADD CONSTRAINT fk_producto_color_material FOREIGN KEY (color_material_id) REFERENCES material (id);
