-- Cada área puede tener un responsable y un suplente que registran sus avances.
-- Mientras un área no tenga ninguno, cualquier empleado del área los registra como antes.
ALTER TABLE areas_trabajo ADD COLUMN responsable_empleado_id BIGINT NULL;
ALTER TABLE areas_trabajo ADD COLUMN suplente_empleado_id BIGINT NULL;
ALTER TABLE areas_trabajo ADD CONSTRAINT fk_area_responsable FOREIGN KEY (responsable_empleado_id) REFERENCES empleados(id);
ALTER TABLE areas_trabajo ADD CONSTRAINT fk_area_suplente FOREIGN KEY (suplente_empleado_id) REFERENCES empleados(id);

-- Trabajador que hizo las piezas. Los avances anteriores quedan sin trabajador.
ALTER TABLE orden_produccion_avance_operacion ADD COLUMN empleado_id BIGINT NULL;
ALTER TABLE orden_produccion_avance_operacion ADD CONSTRAINT fk_op_avance_empleado FOREIGN KEY (empleado_id) REFERENCES empleados(id);
