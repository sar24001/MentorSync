package uam.edu.ni.mentorsync.util;

import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.HexFormat;
import java.util.regex.Pattern;

public final class ClaveUtil {
    static final String PREFIJO = "pbkdf2:";
    static final String FORMATO_HASH = "^" + PREFIJO + "[0-9a-fA-F]{32}:[0-9a-fA-F]{64}$";
    private static final Pattern PATRON_HASH = Pattern.compile(FORMATO_HASH);
    private static final int ITERACIONES = 600_000;

    private ClaveUtil() {
    }

    public static String generar(String clave) {
        byte[] sal = new byte[16];
        new SecureRandom().nextBytes(sal);
        return PREFIJO + HexFormat.of().formatHex(sal) + ":" + HexFormat.of().formatHex(derivar(clave, sal));
    }

    public static boolean coincide(String clave, String almacenada) {
        if (almacenada == null || !PATRON_HASH.matcher(almacenada).matches()) {
            return false;
        }
        String[] partes = almacenada.split(":");
        HexFormat hex = HexFormat.of();
        return MessageDigest.isEqual(derivar(clave, hex.parseHex(partes[1])), hex.parseHex(partes[2]));
    }

    private static byte[] derivar(String clave, byte[] sal) {
        PBEKeySpec especificacion = new PBEKeySpec(clave.toCharArray(), sal, ITERACIONES, 256);
        try {
            return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(especificacion).getEncoded();
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("No se pudo procesar la contraseña.", e);
        } finally {
            especificacion.clearPassword();
        }
    }
}
