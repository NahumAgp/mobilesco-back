-- Cobros de cada venta (anticipos y pagos). El saldo siempre se calcula a partir de los pagos no anulados.
ALTER TABLE pedido_venta ADD COLUMN fecha_limite_pago DATE NULL;
ALTER TABLE pedido_venta ADD COLUMN cancelado_por VARCHAR(150) NULL;
ALTER TABLE pedido_venta ADD COLUMN fecha_cancelacion DATETIME(6) NULL;

-- Evita que una entrega y un avance de producción simultáneos se pisen.
ALTER TABLE pedido_venta ADD COLUMN version BIGINT NOT NULL DEFAULT 0;
ALTER TABLE pedido_venta_detalle ADD COLUMN version BIGINT NOT NULL DEFAULT 0;

CREATE TABLE pago_venta (
    id BIGINT NOT NULL AUTO_INCREMENT,
    pedido_venta_id BIGINT NOT NULL,
    solicitud_id VARCHAR(36) NOT NULL,
    tipo VARCHAR(20) NOT NULL,
    fecha_pago DATE NOT NULL,
    monto DECIMAL(14,2) NOT NULL,
    metodo_pago VARCHAR(60) NOT NULL,
    referencia VARCHAR(120),
    observaciones VARCHAR(500),
    registrado_por VARCHAR(150) NOT NULL,
    fecha_registro DATETIME(6) NOT NULL,
    anulado_por VARCHAR(150),
    fecha_anulacion DATETIME(6),
    motivo_anulacion VARCHAR(500),
    PRIMARY KEY (id),
    CONSTRAINT uk_pago_venta_solicitud UNIQUE (solicitud_id),
    CONSTRAINT fk_pago_venta_pedido FOREIGN KEY (pedido_venta_id) REFERENCES pedido_venta (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE INDEX idx_pago_venta_fecha ON pago_venta (fecha_pago);

INSERT INTO permissions (code, nombre, modulo, vista, descripcion, ruta, tipo, activo)
SELECT 'VIEW_ACCOUNTS_RECEIVABLE', 'Ver cuentas por cobrar', 'Ventas', 'Cuentas por cobrar',
       'Permite abrir y consultar Cuentas por cobrar.', '/ventas/cuentas-por-cobrar', 'VIEW', TRUE
WHERE NOT EXISTS (SELECT 1 FROM permissions WHERE code = 'VIEW_ACCOUNTS_RECEIVABLE');

INSERT INTO permissions (code, nombre, modulo, vista, descripcion, ruta, tipo, activo)
SELECT 'ACTION_ACCOUNTS_RECEIVABLE_EDIT', 'Registrar y anular pagos de clientes', 'Ventas', 'Cuentas por cobrar',
       'Registrar y anular pagos de clientes en Cuentas por cobrar.', '/ventas/cuentas-por-cobrar', 'ACTION', TRUE
WHERE NOT EXISTS (SELECT 1 FROM permissions WHERE code = 'ACTION_ACCOUNTS_RECEIVABLE_EDIT');

INSERT INTO permissions (code, nombre, modulo, vista, descripcion, ruta, tipo, activo)
SELECT 'ACTION_SALES_DELIVERIES', 'Registrar entregas', 'Ventas', 'Ventas',
       'Registrar entregas en Ventas.', '/ventas', 'ACTION', TRUE
WHERE NOT EXISTS (SELECT 1 FROM permissions WHERE code = 'ACTION_SALES_DELIVERIES');

-- Quien ya podía confirmar o cancelar pedidos también cobra y entrega. Logística sólo entrega.
INSERT INTO role_permissions (role_id, permission_id)
SELECT DISTINCT rp.role_id, target.id
FROM role_permissions rp
JOIN permissions source ON source.id = rp.permission_id AND source.code = 'ACTION_SALES_ORDERS_EDIT'
JOIN permissions target ON target.code IN ('VIEW_ACCOUNTS_RECEIVABLE', 'ACTION_ACCOUNTS_RECEIVABLE_EDIT', 'ACTION_SALES_DELIVERIES')
WHERE NOT EXISTS (SELECT 1 FROM role_permissions x WHERE x.role_id = rp.role_id AND x.permission_id = target.id);

INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, target.id
FROM roles r
JOIN permissions target ON target.code IN ('VIEW_SALES_ORDERS', 'ACTION_SALES_DELIVERIES')
WHERE r.name = 'JEFE_LOGISTICA'
  AND NOT EXISTS (SELECT 1 FROM role_permissions x WHERE x.role_id = r.id AND x.permission_id = target.id);

INSERT INTO user_permissions (user_id, permission_id)
SELECT DISTINCT up.user_id, target.id
FROM user_permissions up
JOIN permissions source ON source.id = up.permission_id AND source.code = 'ACTION_SALES_ORDERS_EDIT'
JOIN permissions target ON target.code IN ('VIEW_ACCOUNTS_RECEIVABLE', 'ACTION_ACCOUNTS_RECEIVABLE_EDIT', 'ACTION_SALES_DELIVERIES')
WHERE NOT EXISTS (SELECT 1 FROM user_permissions x WHERE x.user_id = up.user_id AND x.permission_id = target.id);
