-- Índices para las consultas agregadas del módulo de RH (resumen, pendientes, evaluaciones).
CREATE INDEX ix_rh_ausencia_estado ON rh_ausencia (estado, fecha_registro);
CREATE INDEX ix_rh_evaluacion_empleado ON rh_evaluacion (empleado_id, periodo_desde);
CREATE INDEX ix_rh_evaluacion_estado ON rh_evaluacion (estado);
CREATE INDEX ix_rh_vacante_estado ON rh_vacante (estado);
