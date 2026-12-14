-- Configuración de cada formato membretado: folio que sigue, acomodo de los campos y escaneo de la hoja.
CREATE TABLE IF NOT EXISTS formato_membretado (
    tipo VARCHAR(30) NOT NULL,
    folio_siguiente VARCHAR(30) NULL,
    diseno LONGTEXT NULL,
    actualizado_por VARCHAR(150) NULL,
    fecha_actualizacion DATETIME(6) NULL,
    PRIMARY KEY (tipo)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- Aparte para no leer la imagen cada vez que se consulta el folio.
CREATE TABLE IF NOT EXISTS formato_membretado_fondo (
    tipo VARCHAR(30) NOT NULL,
    tipo_contenido VARCHAR(40) NOT NULL,
    contenido LONGBLOB NOT NULL,
    actualizado_por VARCHAR(150) NOT NULL,
    fecha_actualizacion DATETIME(6) NOT NULL,
    PRIMARY KEY (tipo)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

INSERT INTO formato_membretado (tipo) VALUES ('PEDIDO'), ('ORDEN_PRODUCCION'), ('RECIBO_ENTREGA');
