ALTER TABLE centro_trabajo ADD COLUMN area_trabajo_id BIGINT NULL;
ALTER TABLE centro_trabajo ADD CONSTRAINT fk_centro_area_trabajo FOREIGN KEY (area_trabajo_id) REFERENCES areas_trabajo(id);
CREATE INDEX idx_centro_area_trabajo ON centro_trabajo(area_trabajo_id);

ALTER TABLE producto_operacion ADD COLUMN instrucciones_tecnicas TEXT NULL;
ALTER TABLE producto_operacion ADD COLUMN indicaciones_corte TEXT NULL;
ALTER TABLE producto_operacion ADD COLUMN indicaciones_doblez TEXT NULL;
ALTER TABLE producto_operacion ADD COLUMN criterios_calidad TEXT NULL;

ALTER TABLE orden_produccion_operacion ADD COLUMN area_trabajo_id BIGINT NULL;
ALTER TABLE orden_produccion_operacion ADD COLUMN area_nombre_snapshot VARCHAR(120) NULL;
ALTER TABLE orden_produccion_operacion ADD COLUMN instrucciones_snapshot TEXT NULL;
ALTER TABLE orden_produccion_operacion ADD COLUMN cortes_snapshot TEXT NULL;
ALTER TABLE orden_produccion_operacion ADD COLUMN dobleces_snapshot TEXT NULL;
ALTER TABLE orden_produccion_operacion ADD COLUMN calidad_snapshot TEXT NULL;
ALTER TABLE orden_produccion_operacion ADD COLUMN cantidad_completada DECIMAL(14,3) NOT NULL DEFAULT 0;
ALTER TABLE orden_produccion_operacion ADD CONSTRAINT fk_op_operacion_area FOREIGN KEY (area_trabajo_id) REFERENCES areas_trabajo(id);
CREATE INDEX idx_op_operacion_area ON orden_produccion_operacion(area_trabajo_id, estado);

CREATE TABLE orden_produccion_avance_operacion (
    id BIGINT NOT NULL AUTO_INCREMENT,
    operacion_orden_id BIGINT NOT NULL,
    solicitud_id VARCHAR(36) NOT NULL,
    cantidad DECIMAL(14,3) NOT NULL,
    usuario VARCHAR(150) NOT NULL,
    observaciones VARCHAR(500) NULL,
    fecha_registro DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_op_avance_solicitud UNIQUE (solicitud_id),
    CONSTRAINT fk_op_avance_operacion FOREIGN KEY (operacion_orden_id) REFERENCES orden_produccion_operacion(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE orden_produccion_material_partida (
    id BIGINT NOT NULL AUTO_INCREMENT,
    orden_detalle_id BIGINT NOT NULL,
    insumo_id BIGINT NOT NULL,
    codigo_snapshot VARCHAR(150) NOT NULL,
    nombre_snapshot VARCHAR(150) NOT NULL,
    unidad_snapshot VARCHAR(20) NOT NULL,
    cantidad_requerida DECIMAL(16,4) NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_op_material_partida UNIQUE (orden_detalle_id, insumo_id),
    CONSTRAINT fk_op_material_detalle FOREIGN KEY (orden_detalle_id) REFERENCES orden_produccion_detalle(id),
    CONSTRAINT fk_op_material_insumo FOREIGN KEY (insumo_id) REFERENCES insumo(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
