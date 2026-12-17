-- Producto terminado por color de estructura (etapa 1 del plan de almacenes de producto).
-- Ventas captura el color en cada partida de la cotización; pasa al pedido y de ahí a la orden.
-- El inventario de producto terminado se separa por producto y color.

ALTER TABLE cotizacion_detalle ADD COLUMN color_estructura VARCHAR(60) NULL;
ALTER TABLE pedido_venta_detalle ADD COLUMN color_estructura VARCHAR(60) NULL;

-- Los pedidos que ya tienen orden toman el color que Producción capturó en ella.
UPDATE pedido_venta_detalle pd
SET color_estructura = (
    SELECT MAX(UPPER(TRIM(od.color_estructura)))
    FROM orden_produccion_detalle od
    JOIN orden_produccion o ON o.id = od.orden_produccion_id
    WHERE od.pedido_venta_detalle_id = pd.id AND o.estado <> 'CANCELADA'
      AND od.color_estructura IS NOT NULL AND TRIM(od.color_estructura) <> ''
);

UPDATE pedido_venta_detalle SET color_estructura = 'NEGRO' WHERE color_estructura IS NULL OR TRIM(color_estructura) = '';
UPDATE cotizacion_detalle SET color_estructura = 'NEGRO' WHERE color_estructura IS NULL OR TRIM(color_estructura) = '';

-- Lo que había se queda como «SIN COLOR» hasta repartirlo; lo reservado se mueve al color de su pedido.
ALTER TABLE inventario_producto_terminado ADD COLUMN color VARCHAR(60) NOT NULL DEFAULT 'SIN COLOR' AFTER producto_id;
ALTER TABLE inventario_producto_terminado ADD CONSTRAINT uk_inventario_pt_producto_color UNIQUE (producto_id, color);
ALTER TABLE inventario_producto_terminado DROP INDEX uk_inventario_pt_producto;

INSERT INTO inventario_producto_terminado (producto_id, color, existencia, reservado, fecha_actualizacion)
SELECT pd.producto_id, pd.color_estructura, SUM(pd.cantidad_reservada), SUM(pd.cantidad_reservada), CURRENT_TIMESTAMP(6)
FROM pedido_venta_detalle pd
JOIN pedido_venta p ON p.id = pd.pedido_venta_id
WHERE pd.cantidad_reservada > 0 AND p.estado <> 'CANCELADO'
GROUP BY pd.producto_id, pd.color_estructura;

UPDATE inventario_producto_terminado i
SET existencia = GREATEST(existencia - COALESCE((
        SELECT SUM(pd.cantidad_reservada) FROM pedido_venta_detalle pd
        JOIN pedido_venta p ON p.id = pd.pedido_venta_id
        WHERE pd.producto_id = i.producto_id AND pd.cantidad_reservada > 0 AND p.estado <> 'CANCELADO'
    ), 0), 0),
    reservado = GREATEST(reservado - COALESCE((
        SELECT SUM(pd.cantidad_reservada) FROM pedido_venta_detalle pd
        JOIN pedido_venta p ON p.id = pd.pedido_venta_id
        WHERE pd.producto_id = i.producto_id AND pd.cantidad_reservada > 0 AND p.estado <> 'CANCELADO'
    ), 0), 0)
WHERE i.color = 'SIN COLOR';

ALTER TABLE inventario_producto_terminado ALTER COLUMN color DROP DEFAULT;

-- Ajustes de producto terminado (conteo inicial y correcciones): quien ya ajusta existencias de insumos.
INSERT INTO permissions (code, nombre, modulo, vista, descripcion, ruta, tipo, activo)
SELECT 'ACTION_FINISHED_GOODS_ADJUST', 'Ajustar producto terminado', 'Almacén', 'Producto terminado',
       'Permite registrar entradas y salidas de producto terminado libre con motivo.', '/almacen/producto-terminado', 'ACTION', TRUE
WHERE NOT EXISTS (SELECT 1 FROM permissions WHERE code = 'ACTION_FINISHED_GOODS_ADJUST');

INSERT INTO role_permissions (role_id, permission_id)
SELECT DISTINCT rp.role_id, target.id
FROM role_permissions rp
JOIN permissions source ON source.id = rp.permission_id AND source.code = 'ACTION_STOCK_ADJUSTMENTS'
JOIN permissions target ON target.code = 'ACTION_FINISHED_GOODS_ADJUST'
WHERE NOT EXISTS (SELECT 1 FROM role_permissions x WHERE x.role_id = rp.role_id AND x.permission_id = target.id);

INSERT INTO user_permissions (user_id, permission_id)
SELECT DISTINCT up.user_id, target.id
FROM user_permissions up
JOIN permissions source ON source.id = up.permission_id AND source.code = 'ACTION_STOCK_ADJUSTMENTS'
JOIN permissions target ON target.code = 'ACTION_FINISHED_GOODS_ADJUST'
WHERE NOT EXISTS (SELECT 1 FROM user_permissions x WHERE x.user_id = up.user_id AND x.permission_id = target.id);
