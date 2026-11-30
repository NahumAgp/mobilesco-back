ALTER TABLE empleados ADD COLUMN email VARCHAR(190) NULL;
-- Subconsulta en lugar de UPDATE ... JOIN para que también corra en H2 (pruebas). users.empleado_id es único.
UPDATE empleados SET email = (SELECT u.email FROM users u WHERE u.empleado_id = empleados.id)
WHERE EXISTS (SELECT 1 FROM users u WHERE u.empleado_id = empleados.id);
ALTER TABLE users ADD COLUMN google_subject VARCHAR(255) NULL;
CREATE UNIQUE INDEX uk_users_google_subject ON users (google_subject);
CREATE TABLE password_reset_tokens (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT NOT NULL,
    token_hash VARCHAR(64) NOT NULL,
    expires_at DATETIME(6) NOT NULL,
    used_at DATETIME(6) NULL,
    CONSTRAINT uk_password_reset_hash UNIQUE (token_hash),
    CONSTRAINT fk_password_reset_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
