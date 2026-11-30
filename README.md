# mobilesco-back

## Empleados, acceso y recuperación

- `POST /api/v1/empleados` registra el expediente y su correo de contacto sin crear un usuario. El acceso se concede mediante una invitación vinculada al `empleadoId` y un rol, desde la ficha del empleado o Usuarios.
- Las contraseñas ya no se cambian desde la ficha del empleado. `POST /api/v1/auth/password-recovery` solicita un enlace por correo y `POST /api/v1/auth/password-reset` lo consume una sola vez (30 minutos). La solicitud responde igual para correos existentes e inexistentes. Configura `SMTP_HOST`, `SMTP_PORT`, `SMTP_USERNAME`, `SMTP_PASSWORD`, `PASSWORD_RESET_FROM` y `PASSWORD_RESET_BASE_URL` (URL pública del frontend). Sin SMTP configurado, el endpoint responde 503.
- Para Google, crea un cliente OAuth **Web application** en Google Cloud, configura sus orígenes JavaScript autorizados, y usa el mismo ID en `GOOGLE_CLIENT_ID` del backend y `VITE_GOOGLE_CLIENT_ID` del frontend. En Docker Compose, `GOOGLE_CLIENT_ID` se propaga a ambos. Google solo permite iniciar sesión a usuarios activos ya autorizados; el primer acceso vincula el `sub` verificado. La recuperación de la contraseña de Google se hace en [Google Account Recovery](https://accounts.google.com/signin/recovery).

Backend del ERP Mobilesco construido con Spring Boot.

## Comandos utiles

```bash
mvn -DskipTests compile
mvn test
```

## Cambios importantes recientes

### Catalogo administrable de tipos de insumo

- Se agrego el modulo `tipoinsumo`.
- El catalogo ahora se persiste en base de datos en la tabla `tipo_insumo_catalogo`.
- El seeder carga tipos base iniciales si no existen.

### API nueva

Base path:

```txt
/api/v1/tipos-insumo
```

Endpoints principales:

- `GET /api/v1/tipos-insumo`
- `GET /api/v1/tipos-insumo?soloActivos=true`
- `GET /api/v1/tipos-insumo/preview-codigo?nombre=Metalico`
- `POST /api/v1/tipos-insumo`
- `PUT /api/v1/tipos-insumo/{id}`
- `PATCH /api/v1/tipos-insumo/{id}/estado`

### Regla del codigo

- El codigo sugerido usa 1 letra.
- Si ya existe, intenta con 2 letras.
- Si sigue ocupado, intenta con 3 letras.
- El maximo permitido para autogeneracion es 3 caracteres.

### Proveedores

- `Proveedor` ya no usa un enum fijo para `tipoInsumo`.
- Ahora se relaciona con el catalogo de tipos por codigo.
- El response del modulo devuelve `tipoInsumo` y `tipoInsumoNombre`.
- `calificacionProveedor` guarda una puntuacion opcional de `0.00` a `100.00`; `null` significa que el proveedor aun no ha sido evaluado.
- Un algoritmo externo puede actualizar solo ese dato mediante `PATCH /api/v1/proveedores/{id}/calificacion` con el cuerpo `{"calificacionProveedor": 87.45}`.
- El algoritmo debe identificar al proveedor por `id`, no por razon social.

### Compatibilidad MySQL

- Flyway crea las instalaciones nuevas con `utf8mb4_unicode_ci`.
- La adopcion de una base existente valida las collations criticas y detiene el arranque si requieren una migracion explicita.

## Nota de compatibilidad

- Al editar un tipo de insumo se conserva el codigo actual para no romper relaciones existentes.

## Migraciones de base de datos

- Flyway es la unica autoridad de cambios de esquema.
- Hibernate usa `ddl-auto=validate` en todos los ambientes.
- Las instalaciones nuevas ejecutan las migraciones automaticamente.
- Las instalaciones existentes requieren backup, preflight y un baseline controlado.
- No edites una migracion aplicada ni uses `flyway repair` como rollback.

Consulta [la guia operativa](../Recursos/Doc/database-migrations.md) antes de adoptar Flyway o desplegar una migracion.
