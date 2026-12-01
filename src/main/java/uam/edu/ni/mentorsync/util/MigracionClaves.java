package uam.edu.ni.mentorsync.util;

import java.sql.Connection;
import java.sql.SQLException;

final class MigracionClaves {
    private MigracionClaves() {
    }

    static void ejecutar(Connection conexion) throws SQLException {
        try (var sql = conexion.createStatement()) {
            if (tieneRestriccion(conexion)) {
                return;
            }
            sql.execute("lock table mentorsync_seguridad.usuarios in access exclusive mode");
            if (tieneRestriccion(conexion)) {
                return;
            }

            try (var seleccionar = conexion.prepareStatement("""
                    select id, password from mentorsync_seguridad.usuarios where password !~ ?
                    """);
                 var actualizar = conexion.prepareStatement("""
                    update mentorsync_seguridad.usuarios set password = ? where id = ?
                    """)) {
                seleccionar.setString(1, ClaveUtil.FORMATO_HASH);
                try (var filas = seleccionar.executeQuery()) {
                    while (filas.next()) {
                        String clave = filas.getString("password");
                        if (clave.startsWith(ClaveUtil.PREFIJO)) {
                            throw new SQLException("Existe un hash PBKDF2 inválido en la tabla de usuarios.");
                        }
                        actualizar.setString(1, ClaveUtil.generar(clave));
                        actualizar.setLong(2, filas.getLong("id"));
                        actualizar.executeUpdate();
                    }
                }
            }

            sql.execute("""
                    alter table mentorsync_seguridad.usuarios
                    add constraint usuarios_password_hash check (password ~ '%s')
                    """.formatted(ClaveUtil.FORMATO_HASH));
        }
    }

    private static boolean tieneRestriccion(Connection conexion) throws SQLException {
        try (var sql = conexion.createStatement();
             var fila = sql.executeQuery("""
                     select exists (
                         select 1 from pg_catalog.pg_constraint
                         where conrelid = 'mentorsync_seguridad.usuarios'::regclass
                             and conname = 'usuarios_password_hash'
                     )
                     """)) {
            fila.next();
            return fila.getBoolean(1);
        }
    }
}
