-- Color de la estructura metálica de cada partida (columna ESTRUCTURA del formato impreso de la orden).
ALTER TABLE orden_produccion_detalle ADD COLUMN color_estructura VARCHAR(60) NULL;
