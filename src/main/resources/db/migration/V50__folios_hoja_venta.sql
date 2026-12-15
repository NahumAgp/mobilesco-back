-- Folio preimpreso de la hoja membretada en que se imprimió cada documento de la venta
-- (pedido, orden de producción, recibo de entrega). Empalma el folio del sistema con el del papel.
CREATE TABLE IF NOT EXISTS folio_hoja_venta (
    id BIGINT NOT NULL AUTO_INCREMENT,
    pedido_venta_id BIGINT NOT NULL,
    tipo VARCHAR(30) NOT NULL,
    folio VARCHAR(30) NOT NULL,
    registrado_por VARCHAR(150) NOT NULL,
    fecha_registro DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_folio_hoja_venta_tipo_folio UNIQUE (tipo, folio),
    CONSTRAINT fk_folio_hoja_venta_pedido FOREIGN KEY (pedido_venta_id) REFERENCES pedido_venta (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE INDEX idx_folio_hoja_venta_pedido ON folio_hoja_venta (pedido_venta_id);
