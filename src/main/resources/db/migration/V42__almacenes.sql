-- Almacenes de insumos distribuidos (Generales, Carpinteria, Herreria, Tapizado).
-- Cada insumo vive en un solo almacen; la existencia sigue siendo una sola por insumo.
-- La encargada de almacen registra salidas y ajustes de todos los almacenes.

CREATE TABLE IF NOT EXISTS almacen (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    nombre VARCHAR(120) NOT NULL,
    nombre_normalizado VARCHAR(120) NOT NULL,
    descripcion VARCHAR(255) NULL,
    activo BIT NOT NULL,
    fecha_registro DATE NOT NULL,
    CONSTRAINT uk_almacen_nombre_normalizado UNIQUE (nombre_normalizado)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

INSERT INTO almacen (nombre, nombre_normalizado, descripcion, activo, fecha_registro)
SELECT 'Generales', 'generales', 'Insumos de uso general', TRUE, CURRENT_DATE
WHERE NOT EXISTS (SELECT 1 FROM almacen WHERE nombre_normalizado = 'generales');

INSERT INTO almacen (nombre, nombre_normalizado, descripcion, activo, fecha_registro)
SELECT 'Carpintería', 'carpinteria', 'Insumos del área de carpintería', TRUE, CURRENT_DATE
WHERE NOT EXISTS (SELECT 1 FROM almacen WHERE nombre_normalizado = 'carpinteria');

INSERT INTO almacen (nombre, nombre_normalizado, descripcion, activo, fecha_registro)
SELECT 'Herrería', 'herreria', 'Insumos del área de herrería', TRUE, CURRENT_DATE
WHERE NOT EXISTS (SELECT 1 FROM almacen WHERE nombre_normalizado = 'herreria');

INSERT INTO almacen (nombre, nombre_normalizado, descripcion, activo, fecha_registro)
SELECT 'Tapizado', 'tapizado', 'Insumos del área de tapizado', TRUE, CURRENT_DATE
WHERE NOT EXISTS (SELECT 1 FROM almacen WHERE nombre_normalizado = 'tapizado');

ALTER TABLE insumo ADD COLUMN almacen_id BIGINT NULL;
ALTER TABLE insumo ADD CONSTRAINT fk_insumo_almacen FOREIGN KEY (almacen_id) REFERENCES almacen (id);
CREATE INDEX idx_insumo_almacen ON insumo (almacen_id);

-- Los insumos existentes quedan en Generales; la encargada los reubica desde Insumos.
UPDATE insumo
SET almacen_id = (SELECT id FROM almacen WHERE nombre_normalizado = 'generales')
WHERE almacen_id IS NULL AND conjunto = FALSE;

INSERT INTO permissions (code, nombre, modulo, vista, descripcion, ruta, tipo, activo)
SELECT 'VIEW_WAREHOUSES', 'Ver almacenes', 'Almacén', 'Almacenes',
       'Permite abrir y consultar Almacenes.', '/insumos/almacenes', 'VIEW', TRUE
WHERE NOT EXISTS (SELECT 1 FROM permissions WHERE code = 'VIEW_WAREHOUSES');

INSERT INTO permissions (code, nombre, modulo, vista, descripcion, ruta, tipo, activo)
SELECT 'ACTION_WAREHOUSES_MANAGE', 'Crear, editar y desactivar almacenes', 'Almacén', 'Almacenes',
       'Crear, editar y desactivar almacenes en Almacenes.', '/insumos/almacenes', 'ACTION', TRUE
WHERE NOT EXISTS (SELECT 1 FROM permissions WHERE code = 'ACTION_WAREHOUSES_MANAGE');

-- Quien ve insumos ve almacenes; quien edita insumos administra almacenes.
INSERT INTO role_permissions (role_id, permission_id)
SELECT DISTINCT rp.role_id, target.id
FROM role_permissions rp
JOIN permissions source ON source.id = rp.permission_id AND source.code = 'VIEW_INVENTORY'
JOIN permissions target ON target.code = 'VIEW_WAREHOUSES'
WHERE NOT EXISTS (SELECT 1 FROM role_permissions x WHERE x.role_id = rp.role_id AND x.permission_id = target.id);

INSERT INTO role_permissions (role_id, permission_id)
SELECT DISTINCT rp.role_id, target.id
FROM role_permissions rp
JOIN permissions source ON source.id = rp.permission_id AND source.code = 'ACTION_INVENTORY_EDIT'
JOIN permissions target ON target.code = 'ACTION_WAREHOUSES_MANAGE'
WHERE NOT EXISTS (SELECT 1 FROM role_permissions x WHERE x.role_id = rp.role_id AND x.permission_id = target.id);

-- La encargada de almacen administra los almacenes.
INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, target.id
FROM roles r
JOIN permissions target ON target.code IN ('VIEW_WAREHOUSES', 'ACTION_WAREHOUSES_MANAGE')
WHERE r.name = 'JEFE_ALMACEN'
  AND NOT EXISTS (SELECT 1 FROM role_permissions x WHERE x.role_id = r.id AND x.permission_id = target.id);
