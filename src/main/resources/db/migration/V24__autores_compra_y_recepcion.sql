alter table compra add column realizado_por varchar(150) null;

alter table kardex add column entregado_por varchar(150) null;
alter table kardex add column recibido_por varchar(150) null;
alter table kardex add column recepcion_id varchar(36) null;
