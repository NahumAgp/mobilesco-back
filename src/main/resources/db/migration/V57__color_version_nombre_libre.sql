-- Versiones del color con nombre libre: la foto de un color ya no se liga a un material del
-- catálogo, sino a un nombre que la identifica ("FORMAICA", "Formaica brillante", "Tela lisa"...).
-- El producto guarda el nombre de la versión que lleva; NULL = color sólido (su hex).

CREATE TABLE IF NOT EXISTS color_version (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    color_id BIGINT NOT NULL,
    nombre VARCHAR(120) NOT NULL,
    url_imagen VARCHAR(500) NOT NULL,
    created_at DATETIME(6) NULL,
    CONSTRAINT uk_color_version UNIQUE (color_id, nombre),
    CONSTRAINT fk_color_version_color FOREIGN KEY (color_id) REFERENCES colores (id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- Las fotos por material que ya existen pasan a versiones con el nombre de su material.
INSERT INTO color_version (color_id, nombre, url_imagen, created_at)
SELECT cmi.color_id, m.nombre, cmi.url_imagen, cmi.created_at
FROM color_material_imagen cmi
JOIN material m ON m.id = cmi.material_id;

ALTER TABLE producto ADD COLUMN color_version VARCHAR(120) NULL;

-- Cada producto conserva la foto que ya mostraba: la de su versión elegida o, si no tenía,
-- la del material del producto, siempre que el color tenga esa foto.
-- (Subconsulta en lugar de UPDATE ... JOIN para que también corra en H2 de las pruebas.)
UPDATE producto
SET color_version = (
    SELECT v.nombre
    FROM color_version v
    JOIN material m ON m.nombre = v.nombre
    WHERE v.color_id = producto.color_id
      AND m.id = COALESCE(producto.color_material_id, producto.material_id)
);

ALTER TABLE producto DROP FOREIGN KEY fk_producto_color_material;
ALTER TABLE producto DROP COLUMN color_material_id;

DROP TABLE color_material_imagen;
