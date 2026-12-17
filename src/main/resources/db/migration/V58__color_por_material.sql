-- Colores por material: cada material tiene sus colores (BLANCO en PANELART, BLANCO en
-- POLIPROPILENO). El color sigue siendo uno (mismo código y hex); en cada material lleva su
-- foto o va en color sólido (url_imagen NULL: se usa el hex).
-- Sustituye a las versiones con nombre libre (V57).

CREATE TABLE IF NOT EXISTS color_material (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    color_id BIGINT NOT NULL,
    material_id BIGINT NOT NULL,
    url_imagen VARCHAR(500) NULL,
    created_at DATETIME(6) NULL,
    CONSTRAINT uk_color_material UNIQUE (color_id, material_id),
    CONSTRAINT fk_color_material_color FOREIGN KEY (color_id) REFERENCES colores (id) ON DELETE CASCADE,
    CONSTRAINT fk_color_material_material FOREIGN KEY (material_id) REFERENCES material (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- Cada material arranca con los colores que ya usan sus productos (en sólido).
INSERT INTO color_material (color_id, material_id, created_at)
SELECT DISTINCT p.color_id, p.material_id, CURRENT_TIMESTAMP
FROM producto p
WHERE p.color_id IS NOT NULL AND p.material_id IS NOT NULL;

-- Las fotos de versiones cuyo nombre es el de un material pasan a ese material.
-- (Subconsultas en lugar de UPDATE ... JOIN para que también corra en H2 de las pruebas.)
UPDATE color_material
SET url_imagen = (
    SELECT MAX(v.url_imagen)
    FROM color_version v
    JOIN material m ON m.nombre = v.nombre
    WHERE v.color_id = color_material.color_id
      AND m.id = color_material.material_id
);

INSERT INTO color_material (color_id, material_id, url_imagen, created_at)
SELECT v.color_id, m.id, MAX(v.url_imagen), CURRENT_TIMESTAMP
FROM color_version v
JOIN material m ON m.nombre = v.nombre
WHERE NOT EXISTS (
    SELECT 1 FROM color_material cm
    WHERE cm.color_id = v.color_id AND cm.material_id = m.id
)
GROUP BY v.color_id, m.id;

ALTER TABLE producto DROP COLUMN color_version;
DROP TABLE color_version;
