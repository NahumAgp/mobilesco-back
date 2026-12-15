-- Acomodo fisico de los anaqueles en el mapa: en que pared o pasillo estan y en que orden.
-- El anaquel es el texto de insumo.ubicacion en mayusculas; los que no aparecen aqui se muestran al final.
CREATE TABLE IF NOT EXISTS almacen_anaquel (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    almacen_id BIGINT NOT NULL,
    posicion INT NOT NULL,
    anaquel VARCHAR(255) NOT NULL,
    zona VARCHAR(60) NULL,
    CONSTRAINT uk_almacen_anaquel_posicion UNIQUE (almacen_id, posicion),
    CONSTRAINT fk_almacen_anaquel_almacen FOREIGN KEY (almacen_id) REFERENCES almacen (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
