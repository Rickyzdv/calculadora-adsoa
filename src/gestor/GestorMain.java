package gestor;

import java.io.BufferedReader;
import java.io.File;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.net.Socket;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import comun.Config;
import comun.Protocolo;
import comun.Sha;
import comun.Topologia;
import javafx.application.Application;

// Gestor de Servicios. La parte de red; la ventana vive en VentanaGestor.
//
// Uso:
//   java --module-path <javafx>/lib --add-modules javafx.controls -cp out gestor.GestorMain gestor1 5001
//   ... gestor.GestorMain gestor1 5001 --desplegar   -> ademas hace el despliegue estandar al arrancar
//
// El gestor es una celula mas: se conecta a CUALQUIER nodo y habla por el
// Campo de Datos con Codigos de Contenido. No tiene ningun privilegio de red.
//   - La topologia la arma con los latidos que ve pasar (clase Topologia),
//     igual que cualquier celula. No hay un registro al cual preguntarle.
//   - Sus ordenes (GEN_ALTA, GEN_BAJA, GEN_MOD) viajan por broadcast y llevan
//     el nombre de la celula destino; solo esa celula las obedece.
//   - Si el gestor se cierra, el sistema sigue igual: las celulas conservan sus
//     genes y el nivel requerido de cada servicio sigue viajando en sus latidos.
public class GestorMain {

    public static String miId = "gestor1";
    public static String contacto = "5001";
    public static boolean desplegarAlInicio = false;
    public static PrintWriter salida;
    public static VentanaGestor ventana;

    public static Topologia topo = new Topologia();
    public static String miNodo = "?"; // lo aprendo de la huella de lo que me llega

    // Los cuatro servicios de la calculadora, para el despliegue estandar
    public static final String[] BASICOS = { "SUM", "SUB", "MUL", "DIV" };

    // Ordenes que mande y todavia no me contestan: folio -> descripcion
    public static Map<String, String> ordenes = new HashMap<>();
    // Ajuste de nivel que aplico SOLO si la orden salio bien: folio -> {servicio, nivel}
    public static Map<String, String[]> ajustes = new HashMap<>();

    public static void main(String[] args) {
        List<String> lista = new ArrayList<>(Arrays.asList(args));
        desplegarAlInicio = lista.remove("--desplegar");
        if (lista.size() > 0) {
            miId = lista.get(0);
        }
        if (lista.size() > 1) {
            contacto = lista.get(1);
        }
        Application.launch(VentanaGestor.class);
    }

    public static void conectar(VentanaGestor v) throws Exception {
        ventana = v;
        String host = "localhost";
        String puerto = contacto;
        if (contacto.contains(":")) {
            host = contacto.split(":")[0];
            puerto = contacto.split(":")[1];
        }
        Socket conexion = new Socket(host, Integer.parseInt(puerto));
        conexion.setTcpNoDelay(true);
        BufferedReader entrada = new BufferedReader(new InputStreamReader(conexion.getInputStream()));
        salida = new PrintWriter(conexion.getOutputStream(), true);

        salida.println("HELLO|GESTOR|" + miId);
        ventana.mostrarLinea(miId + " conectado al nodo en " + contacto);

        Thread escucha = new Thread(() -> {
            try {
                String mensaje;
                while ((mensaje = entrada.readLine()) != null) {
                    try {
                        procesar(Protocolo.separar(mensaje));
                    } catch (Exception e) {
                    }
                }
            } catch (Exception e) {
            }
            ventana.mostrarLinea("Se perdio la conexion con el nodo.");
        });
        escucha.setDaemon(true);
        escucha.start();

        Thread latido = new Thread(() -> {
            while (true) {
                // Yo no recibo mis propios mensajes: me anoto solo para salir en mi dibujo
                topo.anotarCelula(miId, Protocolo.instancia(miId), "GESTOR", miNodo, "-", "ACTIVA");
                enviar(Protocolo.armar(Protocolo.CEL_LATIDO, miId, "-", "GESTOR", "-", "ACTIVA",
                        topo.nivelesTexto()));
                try {
                    Thread.sleep(Config.LATIDO);
                } catch (InterruptedException e) {
                }
            }
        });
        latido.setDaemon(true);
        latido.start();

        if (desplegarAlInicio) {
            Thread t = new Thread(() -> {
                try {
                    Thread.sleep(5000); // tiempo para escuchar latidos y conocer la topologia
                } catch (InterruptedException e) {
                }
                desplegar();
            });
            t.setDaemon(true);
            t.start();
        }
    }

    public static synchronized void enviar(String mensaje) {
        salida.println(mensaje);
    }

    public static void procesar(String[] p) {
        if (p.length < 5) {
            return;
        }
        // El ultimo que firmo la huella de lo que me llega siempre es mi nodo
        String[] pasos = p[Protocolo.HUELLA].split(">");
        miNodo = pasos[pasos.length - 1].split("#")[0];

        if (topo.procesar(p)) {
            return;
        }
        // Respuesta de una celula a una orden mia (la reconozco por el folio)
        if (p[Protocolo.CODIGO].equals(Protocolo.GEN_RES)) {
            String folio = p[Protocolo.FOLIO];
            String orden;
            String[] ajuste;
            synchronized (GestorMain.class) {
                orden = ordenes.remove(folio);
                ajuste = ajustes.remove(folio);
            }
            if (orden == null) {
                return; // era de otro gestor
            }
            String resultado = p[Protocolo.DATO1];
            ventana.mostrarLinea("<- " + p[Protocolo.ORIGEN] + ": " + resultado);
            if (ajuste != null && resultado.startsWith("OK")) {
                fijarNivel(ajuste[0], Integer.parseInt(ajuste[1]));
            }
        }
    }

    // ---------------- Genes disponibles en disco ----------------

    public static List<String> genesEnDisco() {
        List<String> lista = new ArrayList<>();
        File[] archivos = new File("genes").listFiles();
        if (archivos != null) {
            for (File f : archivos) {
                if (f.getName().endsWith(".jar")) {
                    lista.add(f.getName());
                }
            }
        }
        lista.sort(null);
        return lista;
    }

    // SUM-v2.jar -> SUM
    public static String servicioDeArchivo(String archivo) {
        return archivo.split("-")[0];
    }

    // ---------------- Ordenes ----------------

    private static void ordenar(String codigo, String celula, String descripcion, String[] ajuste,
            String... datos) {
        String id = Protocolo.nuevoId(miId);
        String[] todos = new String[datos.length + 1];
        todos[0] = celula;
        System.arraycopy(datos, 0, todos, 1, datos.length);
        synchronized (GestorMain.class) {
            ordenes.put(id, descripcion);
            if (ajuste != null) {
                ajustes.put(id, ajuste);
            }
        }
        enviar(Protocolo.armarConId(codigo, id, miId, null, todos));
        ventana.mostrarLinea("-> " + codigo + " a " + celula + ": " + descripcion + "  (folio " + id + ")");
    }

    // ajustar = cambiar tambien el nivel requerido del servicio (si la orden sale bien)
    public static void alta(String celula, String archivo, boolean ajustar) {
        String servicio = servicioDeArchivo(archivo);
        String[] ajuste = null;
        if (ajustar) {
            int nuevo = Math.max(topo.nivel(servicio), topo.conGen(servicio).size() + 1);
            ajuste = new String[] { servicio, "" + nuevo };
        }
        try {
            String sha = Sha.de(new File("genes", archivo));
            ordenar(Protocolo.GEN_ALTA, celula, archivo + " sha256 " + Sha.corto(sha), ajuste, archivo, sha);
        } catch (Exception e) {
            ventana.mostrarLinea("No pude leer genes/" + archivo + ": " + e.getMessage());
        }
    }

    public static void baja(String celula, String servicio, boolean ajustar) {
        String[] ajuste = null;
        if (ajustar) {
            int nuevo = Math.max(0, Math.min(topo.nivel(servicio), topo.conGen(servicio).size() - 1));
            ajuste = new String[] { servicio, "" + nuevo };
        }
        ordenar(Protocolo.GEN_BAJA, celula, servicio, ajuste, servicio);
    }

    public static void modificar(String celula, String archivo) {
        try {
            String sha = Sha.de(new File("genes", archivo));
            ordenar(Protocolo.GEN_MOD, celula, archivo + " sha256 " + Sha.corto(sha), null, archivo, sha);
        } catch (Exception e) {
            ventana.mostrarLinea("No pude leer genes/" + archivo + ": " + e.getMessage());
        }
    }

    // orden: SILENCIAR, REANUDAR o MATAR (inyeccion de fallas para las pruebas)
    public static void control(String celula, String orden) {
        ordenar(Protocolo.CEL_CTRL, celula, orden, null, orden);
    }

    // Nivel requerido de un servicio. La version es la hora: el valor mas nuevo gana.
    public static void fijarNivel(String servicio, int nivel) {
        long version = System.currentTimeMillis();
        topo.adoptarNivel(servicio, nivel, version);
        enviar(Protocolo.armar(Protocolo.SRV_NIVEL, miId, "-", servicio, "" + nivel, "" + version));
        ventana.mostrarLinea("-> SRV_NIVEL: nivel requerido de " + servicio + " = " + nivel);
    }

    // DESPLIEGUE ESTANDAR: usa la topologia para dejar, en cada nodo, una celula
    // de cada servicio basico. Solo ocupa celulas que esten vacias.
    public static void desplegar() {
        ventana.mostrarLinea("Despliegue estandar: una celula de cada servicio basico por nodo");
        int ordenadas = 0;
        for (Topologia.Nodo nodo : topo.nodos()) {
            List<String> vacias = new ArrayList<>();
            List<Topologia.Celula> delNodo = topo.deNodo(nodo.id);
            for (Topologia.Celula c : delNodo) {
                if (c.tipo.equals("SERVER") && c.genes.isEmpty()) {
                    vacias.add(c.id);
                }
            }
            for (String servicio : BASICOS) {
                boolean yaHay = false;
                for (Topologia.Celula c : delNodo) {
                    if (c.tieneGen(servicio)) {
                        yaHay = true;
                    }
                }
                if (yaHay) {
                    continue;
                }
                if (vacias.isEmpty()) {
                    ventana.mostrarLinea("   " + nodo.id + " no tiene celula vacia para " + servicio);
                    continue;
                }
                alta(vacias.remove(0), servicio + "-v1.jar", false);
                ordenadas++;
            }
        }
        ventana.mostrarLinea("   " + ordenadas + " altas ordenadas");

        // Cuando las celulas ya anunciaron sus genes, fijo el nivel requerido de
        // cada servicio en lo que quedo desplegado
        try {
            Thread.sleep(2000);
        } catch (InterruptedException e) {
        }
        for (String servicio : BASICOS) {
            int activas = topo.conGen(servicio).size();
            if (activas > 0) {
                fijarNivel(servicio, activas);
            }
        }
    }
}
