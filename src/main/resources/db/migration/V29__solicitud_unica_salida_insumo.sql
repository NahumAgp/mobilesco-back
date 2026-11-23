alter table salida_insumo add column solicitud_id varchar(36) null;
alter table salida_insumo add column solicitud_hash varchar(64) null;
create unique index uk_salida_insumo_solicitud on salida_insumo (solicitud_id);
