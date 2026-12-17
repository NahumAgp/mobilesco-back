-- Un color puede mostrarse con su hex de siempre o con una foto (tela, chapa, textura).
-- Si tiene foto, la foto manda al mostrarlo; el hex se conserva como respaldo.
ALTER TABLE colores ADD COLUMN url_imagen VARCHAR(500) NULL;

-- Foto del color en un material concreto: BLANCO en formaica, en panelart, en polipropileno...
-- La variante (material + color) usa esta foto; si no hay, la foto general del color o su hex.
CREATE TABLE IF NOT EXISTS color_material_imagen (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    color_id BIGINT NOT NULL,
    material_id BIGINT NOT NULL,
    url_imagen VARCHAR(500) NOT NULL,
    created_at DATETIME(6) NULL,
    CONSTRAINT uk_color_material_imagen UNIQUE (color_id, material_id),
    CONSTRAINT fk_color_material_imagen_color FOREIGN KEY (color_id) REFERENCES colores (id) ON DELETE CASCADE,
    CONSTRAINT fk_color_material_imagen_material FOREIGN KEY (material_id) REFERENCES material (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
