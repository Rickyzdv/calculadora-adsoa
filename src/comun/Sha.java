package comun;

import java.io.File;
import java.nio.file.Files;
import java.security.MessageDigest;

// Hash SHA-256 de un archivo: una "huella digital" de su contenido.
// Si cambia un solo byte del archivo, el hash sale completamente distinto.
// Se usa para validar que el gen que carga la celula es exactamente el que
// el gestor ordeno instalar.
public class Sha {

    public static String de(File archivo) throws Exception {
        byte[] contenido = Files.readAllBytes(archivo.toPath());
        byte[] hash = MessageDigest.getInstance("SHA-256").digest(contenido);
        String texto = "";
        for (byte b : hash) {
            texto = texto + String.format("%02x", b);
        }
        return texto;
    }

    // Los primeros 8 caracteres, para mostrarlo en pantalla sin que estorbe
    public static String corto(String sha) {
        if (sha == null || sha.length() < 8) {
            return "" + sha;
        }
        return sha.substring(0, 8);
    }
}
