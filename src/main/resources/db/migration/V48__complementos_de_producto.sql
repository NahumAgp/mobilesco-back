-- Complementos de producto: partes que se eligen aparte de la estructura (paleta, asiento, respaldo...).
-- Cada tipo tiene sus modelos (p. ej. PALETA: GOTA FORMAICA, CUADRADA PP) y cada producto puede llevar
-- uno por tipo, con su color. El SKU suma -MODELO-COLOR por complemento, en el orden de los tipos.
-- Es un catálogo aparte de los complementos fabricados de insumos: aquí no se calcula costo.

CREATE TABLE complemento_tipo (
    id BIGINT NOT NULL AUTO_INCREMENT,
    codigo VARCHAR(10) NOT NULL,
    nombre VARCHAR(60) NOT NULL,
    orden INT NOT NULL DEFAULT 0,
    activo BIT(1) NOT NULL DEFAULT 1,
    fecha_registro DATETIME(6) NOT NULL,
    fecha_actualizacion DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_complemento_tipo_codigo UNIQUE (codigo),
    CONSTRAINT uk_complemento_tipo_nombre UNIQUE (nombre)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE complemento_modelo (
    id BIGINT NOT NULL AUTO_INCREMENT,
    tipo_id BIGINT NOT NULL,
    codigo VARCHAR(10) NOT NULL,
    nombre VARCHAR(100) NOT NULL,
    descripcion VARCHAR(255) NULL,
    activo BIT(1) NOT NULL DEFAULT 1,
    fecha_registro DATETIME(6) NOT NULL,
    fecha_actualizacion DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_complemento_modelo_codigo UNIQUE (codigo),
    CONSTRAINT uk_complemento_modelo_tipo_nombre UNIQUE (tipo_id, nombre),
    CONSTRAINT fk_complemento_modelo_tipo FOREIGN KEY (tipo_id) REFERENCES complemento_tipo (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE producto_complemento (
    id BIGINT NOT NULL AUTO_INCREMENT,
    producto_id BIGINT NOT NULL,
    tipo_id BIGINT NOT NULL,
    complemento_modelo_id BIGINT NOT NULL,
    color_id BIGINT NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_producto_complemento_tipo UNIQUE (producto_id, tipo_id),
    CONSTRAINT fk_producto_complemento_producto FOREIGN KEY (producto_id) REFERENCES producto (id),
    CONSTRAINT fk_producto_complemento_tipo FOREIGN KEY (tipo_id) REFERENCES complemento_tipo (id),
    CONSTRAINT fk_producto_complemento_modelo FOREIGN KEY (complemento_modelo_id) REFERENCES complemento_modelo (id),
    CONSTRAINT fk_producto_complemento_color FOREIGN KEY (color_id) REFERENCES colores (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

INSERT INTO complemento_tipo (codigo, nombre, orden, activo, fecha_registro, fecha_actualizacion) VALUES
    ('PAL', 'PALETA', 1, 1, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
    ('ASI', 'ASIENTO', 2, 1, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
    ('RES', 'RESPALDO', 3, 1, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP);
