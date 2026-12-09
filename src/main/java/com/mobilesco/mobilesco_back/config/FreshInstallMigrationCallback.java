package com.mobilesco.mobilesco_back.config;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Locale;

import org.flywaydb.core.api.MigrationVersion;
import org.flywaydb.core.api.callback.Callback;
import org.flywaydb.core.api.callback.Context;
import org.flywaydb.core.api.callback.Event;
import org.springframework.stereotype.Component;

/**
 * Prepara una base vacia para migraciones historicas que solo se probaron sobre
 * instalaciones existentes (creadas por Hibernate y despues tomadas con baseline).
 *
 * <p>V10 elimina {@code uk_nivel_insumo}; en una base nueva ese indice es el unico
 * que sirve a la llave foranea {@code fk_nivel_insumo_nivel} y MySQL rechaza
 * borrarlo. En las bases existentes ya hay un indice propio sobre {@code nivel_id}.
 * Se corrige con un callback (y no editando V10) para no cambiar su checksum en
 * las bases donde ya se aplico: antes de V10 se crea un indice temporal y, cuando
 * V14 crea el indice definitivo {@code idx_nivel_insumo_nivel}, el temporal se borra.</p>
 */
@Component
public class FreshInstallMigrationCallback implements Callback {

    private static final MigrationVersion V10 = MigrationVersion.fromVersion("10");
    private static final MigrationVersion V14 = MigrationVersion.fromVersion("14");
    static final String INDICE_TEMPORAL = "idx_nivel_insumo_nivel_tmp";

    @Override
    public boolean supports(Event event, Context context) {
        return event == Event.BEFORE_EACH_MIGRATE || event == Event.AFTER_EACH_MIGRATE;
    }

    @Override
    public boolean canHandleInTransaction(Event event, Context context) {
        return true;
    }

    @Override
    public void handle(Event event, Context context) {
        if (context.getMigrationInfo() == null) {
            return;
        }
        MigrationVersion version = context.getMigrationInfo().getVersion();
        try {
            if (event == Event.BEFORE_EACH_MIGRATE && V10.equals(version)) {
                asegurarIndiceNivelInsumo(context.getConnection());
            } else if (event == Event.AFTER_EACH_MIGRATE && V14.equals(version)) {
                quitarIndiceTemporal(context.getConnection());
            }
        } catch (SQLException e) {
            throw new IllegalStateException("No fue posible ajustar los indices de nivel_insumo (" + version + ")", e);
        }
    }

    static void asegurarIndiceNivelInsumo(Connection connection) throws SQLException {
        if (!esMysql(connection) || tieneIndicePropioSobreNivel(connection)) {
            return;
        }
        try (Statement statement = connection.createStatement()) {
            statement.execute("CREATE INDEX " + INDICE_TEMPORAL + " ON nivel_insumo (nivel_id)");
        }
    }

    static void quitarIndiceTemporal(Connection connection) throws SQLException {
        if (!esMysql(connection) || !existeIndice(connection, INDICE_TEMPORAL)) {
            return;
        }
        try (Statement statement = connection.createStatement()) {
            statement.execute("DROP INDEX " + INDICE_TEMPORAL + " ON nivel_insumo");
        }
    }

    private static boolean esMysql(Connection connection) throws SQLException {
        String producto = connection.getMetaData().getDatabaseProductName().toLowerCase(Locale.ROOT);
        return producto.contains("mysql") || producto.contains("mariadb");
    }

    private static boolean existeIndice(Connection connection, String nombre) throws SQLException {
        String sql = """
                SELECT COUNT(*)
                  FROM information_schema.statistics
                 WHERE table_schema = DATABASE()
                   AND table_name = 'nivel_insumo'
                   AND index_name = ?
                """;
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, nombre);
            try (ResultSet rs = statement.executeQuery()) {
                return rs.next() && rs.getInt(1) > 0;
            }
        }
    }

    private static boolean tieneIndicePropioSobreNivel(Connection connection) throws SQLException {
        String sql = """
                SELECT COUNT(*)
                  FROM information_schema.statistics
                 WHERE table_schema = DATABASE()
                   AND table_name = 'nivel_insumo'
                   AND column_name = 'nivel_id'
                   AND seq_in_index = 1
                   AND index_name <> 'uk_nivel_insumo'
                """;
        try (PreparedStatement statement = connection.prepareStatement(sql);
             ResultSet rs = statement.executeQuery()) {
            return rs.next() && rs.getInt(1) > 0;
        }
    }

    @Override
    public String getCallbackName() {
        return "fresh-install-migration-callback";
    }
}
