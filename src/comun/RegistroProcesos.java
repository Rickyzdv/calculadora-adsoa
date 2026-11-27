package comun;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Properties;

// Registro de los procesos del sistema en la carpeta logs/.
//
// Por cada proceso que se lanza desde el Panel de Control (o cada clon que
// lanza una celula) se escriben dos archivos:
//   logs/<id>.log    todo lo que el proceso imprime
//   logs/<id>.proc   su PID, su tipo, el puerto del nodo al que pertenece y el
//                    comando completo con que se lanzo (para poder reiniciarlo)
//
// El panel arma su lista de procesos leyendo estos archivos y preguntandole al
// sistema operativo si cada PID sigue vivo. No le pregunta nada a ningun nodo
// ni a ninguna celula: es una herramienta de operacion, fuera del Campo de Datos.
public class RegistroProcesos {

    public static final File CARPETA = new File("logs");

    public static class Proceso {
        public String id;
        public String tipo;     // NODO, CELULA, CLON, GUI o GESTOR
        public String puerto;   // puerto del nodo al que pertenece (o en el que escucha, si es nodo)
        public String padre;    // quien lo lanzo: "panel" o la celula que lo clono
        public long pid;
        public List<String> comando = new ArrayList<>();

        public File log() {
            return new File(CARPETA, id + ".log");
        }

        public boolean vivo() {
            return ProcessHandle.of(pid).map(h -> h.isAlive()).orElse(false);
        }
    }

    public static synchronized void escribir(String id, String tipo, String puerto, String padre,
            long pid, List<String> comando) {
        CARPETA.mkdirs();
        Properties p = new Properties();
        p.setProperty("id", id);
        p.setProperty("tipo", tipo);
        p.setProperty("puerto", puerto);
        p.setProperty("padre", padre);
        p.setProperty("pid", "" + pid);
        p.setProperty("comando", String.join("\t", comando));
        try (FileOutputStream f = new FileOutputStream(new File(CARPETA, id + ".proc"))) {
            p.store(f, "Proceso del sistema ADSOA");
        } catch (Exception e) {
            System.out.println("No pude registrar el proceso " + id + ": " + e.getMessage());
        }
    }

    public static List<Proceso> leer() {
        List<Proceso> lista = new ArrayList<>();
        File[] archivos = CARPETA.listFiles((d, n) -> n.endsWith(".proc"));
        if (archivos == null) {
            return lista;
        }
        for (File a : archivos) {
            Properties p = new Properties();
            try (FileInputStream f = new FileInputStream(a)) {
                p.load(f);
                Proceso pr = new Proceso();
                pr.id = p.getProperty("id");
                pr.tipo = p.getProperty("tipo");
                pr.puerto = p.getProperty("puerto");
                pr.padre = p.getProperty("padre");
                pr.pid = Long.parseLong(p.getProperty("pid"));
                pr.comando = new ArrayList<>(Arrays.asList(p.getProperty("comando").split("\t")));
                lista.add(pr);
            } catch (Exception e) {
                // archivo a medio escribir: se lee en la siguiente vuelta
            }
        }
        return lista;
    }

    // "127.0.0.1:5003" -> "5003";  "5003" -> "5003"
    public static String puertoDe(String direccion) {
        int i = direccion.lastIndexOf(':');
        return i < 0 ? direccion : direccion.substring(i + 1);
    }

    // El ejecutable de Java con el que corre este mismo proceso. Para las
    // ventanas en Windows se usa javaw, que no abre consola.
    public static String java(boolean ventana) {
        String bin = System.getProperty("java.home") + File.separator + "bin" + File.separator;
        boolean windows = System.getProperty("os.name").toLowerCase().contains("win");
        if (windows && ventana && new File(bin + "javaw.exe").isFile()) {
            return bin + "javaw.exe";
        }
        return bin + "java";
    }
}
