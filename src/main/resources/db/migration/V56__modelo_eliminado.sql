-- Modelos quitados de la lista que no se pueden borrar porque ya tienen ventas u otros movimientos:
-- quedan inactivos y marcados como eliminados para conservar el historial, pero no se listan.
ALTER TABLE productos_base
    ADD COLUMN eliminado BIT(1) NOT NULL DEFAULT 0;
