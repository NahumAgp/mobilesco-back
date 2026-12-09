-- Complementos fabricados (asientos, respaldos, paletas, cubiertas): un conjunto de insumos que
-- ademas lleva mano de obra propia. Cada material puede capturarse como consumo / rendimiento
-- (p. ej. 2 capas de triplay / 32 asientos por hoja) con merma; la cantidad efectiva se guarda
-- en insumo_componente.cantidad para que el despiece de inventario no cambie.

ALTER TABLE insumo_componente ADD COLUMN consumo DOUBLE PRECISION NULL;
ALTER TABLE insumo_componente ADD COLUMN rendimiento DOUBLE PRECISION NULL;
ALTER TABLE insumo_componente ADD COLUMN merma_porcentaje DOUBLE PRECISION NULL;

CREATE TABLE IF NOT EXISTS insumo_conjunto_operacion (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    conjunto_id BIGINT NOT NULL,
    operacion_id BIGINT NOT NULL,
    cantidad DOUBLE PRECISION NOT NULL,
    tiempo_minutos DECIMAL(18,6) NULL,
    orden INT NOT NULL DEFAULT 1,
    CONSTRAINT uk_conjunto_operacion UNIQUE (conjunto_id, operacion_id),
    CONSTRAINT ck_conjunto_operacion_cantidad CHECK (cantidad > 0),
    CONSTRAINT fk_conjunto_operacion_conjunto FOREIGN KEY (conjunto_id) REFERENCES insumo(id),
    CONSTRAINT fk_conjunto_operacion_operacion FOREIGN KEY (operacion_id) REFERENCES operacion(id)
);
CREATE INDEX idx_conjunto_operacion_operacion ON insumo_conjunto_operacion(operacion_id);
