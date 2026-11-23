alter table kardex add column salida_insumo_id bigint null;
create index ix_kardex_salida_insumo on kardex (salida_insumo_id, insumo_id);
