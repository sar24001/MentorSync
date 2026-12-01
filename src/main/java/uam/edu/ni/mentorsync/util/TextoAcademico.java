package uam.edu.ni.mentorsync.util;

import java.util.Locale;

public final class TextoAcademico {
    private TextoAcademico() {
    }

    public static String limpiarCodigo(String codigo) {
        return codigo == null ? "" : codigo.strip().toUpperCase(Locale.ROOT);
    }

    public static String limpiarNombre(String nombre) {
        return nombre == null ? "" : nombre.strip().replaceAll("\\s+", " ");
    }

    public static String claveNombre(String nombre) {
        return limpiarNombre(nombre).toLowerCase(Locale.ROOT);
    }
}
