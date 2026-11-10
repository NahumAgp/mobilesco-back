alter table compra add column comprobante_id varchar(36) null;
alter table compra add column comprobante_nombre varchar(128) null;

create table comprobante_compra (
    id varchar(36) not null primary key,
    usuario varchar(150) not null,
    nombre varchar(128) not null,
    tipo varchar(40) not null,
    contenido longblob not null,
    fecha_carga datetime(6) not null,
    compra_id bigint null,
    constraint uq_comprobante_compra unique (compra_id),
    constraint fk_comprobante_compra foreign key (compra_id) references compra (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
