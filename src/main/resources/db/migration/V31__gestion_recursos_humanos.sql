create table rh_expediente (
  id bigint not null auto_increment primary key,
  empleado_id bigint not null,
  jefe_id bigint null,
  puesto varchar(150) null,
  fecha_ingreso date null,
  contacto_emergencia varchar(150) null,
  telefono_emergencia varchar(30) null,
  notas varchar(1000) null,
  unique key uk_rh_expediente_empleado (empleado_id),
  constraint fk_rh_expediente_empleado foreign key (empleado_id) references empleados(id),
  constraint fk_rh_expediente_jefe foreign key (jefe_id) references empleados(id)
);

create table rh_contrato (
  id bigint not null auto_increment primary key,
  empleado_id bigint not null,
  tipo varchar(30) not null,
  fecha_inicio date not null,
  fecha_fin date null,
  salario decimal(16,2) null,
  periodicidad varchar(30) null,
  estado varchar(20) not null,
  notas varchar(1000) null,
  fecha_registro datetime(6) not null,
  index ix_rh_contrato_empleado (empleado_id, fecha_inicio),
  constraint fk_rh_contrato_empleado foreign key (empleado_id) references empleados(id)
);

create table rh_tipo_ausencia (
  id bigint not null auto_increment primary key,
  codigo varchar(30) not null,
  nombre varchar(100) not null,
  requiere_saldo bit not null,
  dias_naturales bit not null,
  pagada bit not null,
  activo bit not null,
  unique key uk_rh_tipo_ausencia_codigo (codigo)
);

insert into rh_tipo_ausencia (codigo,nombre,requiere_saldo,dias_naturales,pagada,activo) values
  ('VACACIONES','Vacaciones',1,0,1,1),
  ('ENFERMEDAD','Enfermedad',0,1,0,1),
  ('PERMISO','Permiso',0,0,0,1);

create table rh_feriado (
  id bigint not null auto_increment primary key,
  fecha date not null,
  nombre varchar(150) not null,
  unique key uk_rh_feriado_fecha (fecha)
);

create table rh_asignacion (
  id bigint not null auto_increment primary key,
  empleado_id bigint not null,
  tipo_id bigint not null,
  ejercicio integer not null,
  dias decimal(8,2) not null,
  motivo varchar(300) null,
  creado_por varchar(190) not null,
  fecha_registro datetime(6) not null,
  index ix_rh_asignacion_saldo (empleado_id, tipo_id, ejercicio),
  constraint fk_rh_asignacion_empleado foreign key (empleado_id) references empleados(id),
  constraint fk_rh_asignacion_tipo foreign key (tipo_id) references rh_tipo_ausencia(id)
);

create table rh_ausencia (
  id bigint not null auto_increment primary key,
  empleado_id bigint not null,
  tipo_id bigint not null,
  desde date not null,
  hasta date not null,
  dias decimal(8,2) not null,
  estado varchar(20) not null,
  motivo varchar(500) null,
  comentario_resolucion varchar(500) null,
  creado_por varchar(190) not null,
  resuelto_por varchar(190) null,
  fecha_resolucion datetime(6) null,
  fecha_registro datetime(6) not null,
  index ix_rh_ausencia_empleado_fechas (empleado_id, desde, hasta),
  constraint fk_rh_ausencia_empleado foreign key (empleado_id) references empleados(id),
  constraint fk_rh_ausencia_tipo foreign key (tipo_id) references rh_tipo_ausencia(id)
);

create table rh_asistencia (
  id bigint not null auto_increment primary key,
  empleado_id bigint not null,
  entrada datetime(6) not null,
  salida datetime(6) null,
  origen varchar(20) not null,
  nota varchar(500) null,
  registrado_por varchar(190) not null,
  index ix_rh_asistencia_empleado_fecha (empleado_id, entrada),
  constraint fk_rh_asistencia_empleado foreign key (empleado_id) references empleados(id)
);

create table rh_vacante (
  id bigint not null auto_increment primary key,
  titulo varchar(150) not null,
  area_trabajo_id bigint null,
  estado varchar(20) not null,
  descripcion varchar(2000) null,
  fecha_apertura date not null,
  fecha_cierre date null,
  constraint fk_rh_vacante_area foreign key (area_trabajo_id) references areas_trabajo(id)
);

create table rh_candidatura (
  id bigint not null auto_increment primary key,
  vacante_id bigint not null,
  nombre varchar(150) not null,
  email varchar(190) null,
  telefono varchar(30) null,
  etapa varchar(30) not null,
  notas varchar(1000) null,
  fecha_registro datetime(6) not null,
  index ix_rh_candidatura_vacante (vacante_id, etapa),
  constraint fk_rh_candidatura_vacante foreign key (vacante_id) references rh_vacante(id)
);

create table rh_evaluacion (
  id bigint not null auto_increment primary key,
  empleado_id bigint not null,
  periodo_desde date not null,
  periodo_hasta date not null,
  estado varchar(20) not null,
  objetivos varchar(2000) null,
  comentarios varchar(2000) null,
  calificacion decimal(4,2) null,
  evaluador varchar(190) not null,
  fecha_registro datetime(6) not null,
  constraint fk_rh_evaluacion_empleado foreign key (empleado_id) references empleados(id)
);
