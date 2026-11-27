package servidor;

import java.io.File;
import java.net.URL;
import java.net.URLClassLoader;
import java.util.jar.JarFile;

import comun.Gen;
import comun.Sha;

// Carga dinamica de microservicios.
//
// Un gen es un archivo .jar en la carpeta genes/ (por ejemplo genes/SUM-v1.jar).
// Adentro trae una clase que implementa la interfaz comun.Gen, y en su
// manifiesto (el "indice" del jar) dice como se llama esa clase:  Gen-Clase: genes.GenSuma
//
// Pasos para que un gen quede activo en una celula:
//   1. LOCALIZAR  que el archivo exista en genes/
//   2. VALIDAR    que su hash SHA-256 sea el que se ordeno instalar, que el jar
//                 declare su clase y que esa clase de verdad implemente Gen
//   3. CARGAR     un URLClassLoader lee el jar del disco y mete la clase a memoria
//   4. ACTIVAR    la celula lo anota en su tabla de genes activos (CelulaServidor)
//   5. DESCARGAR  al darlo de baja se cierra su URLClassLoader: suelta el archivo
//                 y la clase queda libre para que Java la borre de memoria
public class CargadorGenes {

    public static final String CARPETA = "genes";

    // Un gen ya cargado en memoria, con lo necesario para poder descargarlo despues
    public static class GenCargado {
        public Gen gen;
        public String archivo;
        public String sha;
        public URLClassLoader cargador;
    }

    // shaEsperado puede ser null (entonces no se compara el hash)
    public static GenCargado cargar(String archivo, String shaEsperado) throws Exception {

        // 1. LOCALIZAR
        File f = new File(CARPETA, archivo);
        if (!f.isFile()) {
            throw new Exception("no existe " + f.getPath() + " en disco");
        }
        System.out.println("   1. LOCALIZADO en disco: " + f.getPath() + " (" + f.length() + " bytes)");

        // 2. VALIDAR
        String sha = Sha.de(f);
        if (shaEsperado != null && !shaEsperado.equals(sha)) {
            throw new Exception("hash distinto al ordenado (esperaba " + Sha.corto(shaEsperado)
                    + ", el archivo tiene " + Sha.corto(sha) + ")");
        }
        String nombreClase;
        try (JarFile jar = new JarFile(f)) {
            nombreClase = jar.getManifest().getMainAttributes().getValue("Gen-Clase");
        }
        if (nombreClase == null) {
            throw new Exception("el jar no declara Gen-Clase en su manifiesto");
        }

        // 3. CARGAR del disco a memoria
        URLClassLoader cargador = new URLClassLoader(new URL[] { f.toURI().toURL() },
                Gen.class.getClassLoader());
        Object objeto;
        try {
            objeto = cargador.loadClass(nombreClase).getDeclaredConstructor().newInstance();
        } catch (Throwable e) {
            cargador.close();
            throw new Exception("no se pudo cargar la clase " + nombreClase + ": " + e);
        }
        if (!(objeto instanceof Gen)) {
            cargador.close();
            throw new Exception("la clase " + nombreClase + " no implementa la interfaz Gen");
        }
        System.out.println("   2. VALIDADO: sha256 " + Sha.corto(sha) + "..., clase " + nombreClase + " implementa Gen");
        System.out.println("   3. CARGADO en memoria con URLClassLoader");

        GenCargado g = new GenCargado();
        g.gen = (Gen) objeto;
        g.archivo = archivo;
        g.sha = sha;
        g.cargador = cargador;
        return g;
    }

    public static void descargar(GenCargado g) {
        try {
            g.cargador.close();
        } catch (Exception e) {
        }
        System.out.println("   DESCARGADO de memoria: " + g.archivo);
    }
}
