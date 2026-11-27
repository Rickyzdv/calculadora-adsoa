package servidor;

import java.io.BufferedReader;
import java.io.File;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.net.Socket;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.TreeMap;

import comun.Config;
import comun.Historial;
import comun.Protocolo;
import comun.Topologia;
import servidor.CargadorGenes.GenCargado;

// Celula servidor: el programa base.
//
// Uso:
//   java servidor.CelulaServidor cel1-1 5001                 -> arranca vacia, sin genes
//   java servidor.CelulaServidor clon-3fa2 5003 SUM-v1.jar   -> arranca y carga ese gen (asi nacen los clones)
//
// Este programa NO sabe sumar, restar, multiplicar ni dividir. Lo unico que
// sabe hacer es:
//   1. Filtrar por Codigo de Contenido y folio lo que pasa por el Campo de Datos
//   2. Cargar y descargar genes (microservicios) desde disco cuando el gestor lo ordena
//   3. Latir, para que los demas sepan que sigue viva y que genes tiene
//   4. Vigilar a las otras celulas de su mismo servicio y clonarse si faltan
//
// En terminos de ADS: este programa es el ACP (filtra y se comunica) y cada
// gen cargado es un ASM (la logica de negocio).
public class CelulaServidor {

    public static String miId;
    public static String contacto;       // por donde me conecte a mi nodo (puerto o host:puerto)
    public static String miNodo = "?";   // nombre de mi nodo: lo aprendo de la huella de lo que me llega
    public static String archivoCsv;
    public static PrintWriter salida;

    public static Topologia topo = new Topologia();

    // GENES ACTIVOS: servicio -> gen cargado en memoria. Empieza vacio.
    public static Map<String, GenCargado> genes = new TreeMap<>();

    // Solicitudes a las que ya mande ACK y espero que se confirmen: folio -> mensaje
    public static Map<String, String[]> pendientes = new HashMap<>();
    public static Map<String, Long> horaPendiente = new HashMap<>();

    public static boolean silenciada = false; // prueba de fallas: sigo viva pero no atiendo

    // --- Autorrecuperacion ---
    public static long inicio = System.currentTimeMillis();
    public static int clonesLanzados = 0;
    public static String clonEsperado = null;  // clon que lance y todavia no veo latir
    public static long clonDesde = 0;
    public static Set<String> faltabaAntes = new HashSet<>(); // servicios con deficit en la revision anterior
    public static boolean aviseLimite = false;
    public static Random azar = new Random();

    public static void main(String[] args) throws Exception {
        if (args.length < 2) {
            System.out.println("Uso: java servidor.CelulaServidor <id> <nodo> [gen.jar ...]");
            return;
        }
        miId = args[0];
        contacto = args[1];
        archivoCsv = "datos/resultados_" + miId + ".csv";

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

        salida.println("HELLO|SERVER|" + miId);
        System.out.println(miId + " conectada al nodo en " + contacto + ". Genes activos: ninguno");

        // Genes con los que nazco (solo los clones traen; las demas arrancan vacias).
        // Cada uno puede venir como archivo o como archivo@sha256
        for (int i = 2; i < args.length; i++) {
            String archivo = args[i].split("@")[0];
            String sha = args[i].contains("@") ? args[i].split("@")[1] : null;
            System.out.println("Gen heredado: " + archivo);
            System.out.println("   " + alta(archivo, sha));
        }

        new Thread(() -> latir()).start();
        new Thread(() -> vigilar()).start();

        String mensaje;
        while ((mensaje = entrada.readLine()) != null) {
            try {
                procesar(Protocolo.separar(mensaje));
            } catch (Exception e) {
                System.out.println("Mensaje que no pude procesar: " + mensaje + " (" + e + ")");
            }
        }
        // Sin nodo no hay Campo de Datos y la celula no puede cooperar con nadie.
        // Termina; las demas notaran que dejo de latir y recuperaran el servicio.
        System.out.println("Se perdio la conexion con el nodo. La celula termina.");
        System.exit(0);
    }

    public static synchronized void enviar(String mensaje) {
        salida.println(mensaje);
    }

    // ---------------- Filtrado: que atiendo y que ignoro ----------------

    public static void procesar(String[] p) {
        if (p.length < 5) {
            return;
        }
        String codigo = p[Protocolo.CODIGO];
        String folio = p[Protocolo.FOLIO];
        String huella = p[Protocolo.HUELLA];

        // El ultimo que firmo la huella de lo que me llega siempre es mi nodo
        String[] pasos = huella.split(">");
        miNodo = pasos[pasos.length - 1].split("#")[0];

        // Latidos y niveles: actualizan mi copia de la topologia
        if (topo.procesar(p)) {
            return;
        }

        // Ordenes del gestor: solo si vienen dirigidas a mi
        if (codigo.equals(Protocolo.GEN_ALTA) || codigo.equals(Protocolo.GEN_BAJA)
                || codigo.equals(Protocolo.GEN_MOD) || codigo.equals(Protocolo.CEL_CTRL)) {
            if (p[Protocolo.DATO1].equals(miId)) {
                administrar(p);
            }
            return;
        }

        String servicio = Protocolo.servicioDe(codigo);

        if (Protocolo.esSolicitud(codigo)) {
            // INICIO de un evento. Solo me interesa si tengo activo el gen de ese servicio.
            if (!tengoGen(servicio)) {
                System.out.println("   ignoro " + codigo + " " + folio + " (no tengo el gen " + servicio + ")");
                return;
            }
            if (silenciada) {
                System.out.println("   [SILENCIADA] vi " + codigo + " " + folio + " pero no contesto");
                return;
            }
            synchronized (CelulaServidor.class) {
                pendientes.put(folio, p);
                horaPendiente.put(folio, System.currentTimeMillis());
            }
            System.out.println("[EVENTO " + folio + "] " + codigo + " de " + p[Protocolo.ORIGEN] + ": "
                    + p[Protocolo.DATO1] + " " + Protocolo.simbolo(servicio) + " " + p[Protocolo.DATO2]);
            System.out.println("   huella: " + huella);
            // CONFIRMACION: aviso que la recibi y que puedo atenderla
            enviar(Protocolo.armar(servicio + "_ACK", miId, folio));
            System.out.println("   envie " + servicio + "_ACK");

        } else if (Protocolo.esConfirmacion(codigo)) {
            // El evento junto su minimo de ACK. Lo proceso solo si su folio es uno
            // de los que yo tenia pendientes; cualquier otro folio no es asunto mio.
            String[] solicitud;
            synchronized (CelulaServidor.class) {
                solicitud = pendientes.remove(folio);
                horaPendiente.remove(folio);
            }
            if (solicitud != null) {
                System.out.println("[EVENTO " + folio + "] confirmado con " + p[Protocolo.DATO1] + " ACK. Proceso.");
                new Thread(() -> atender(solicitud)).start();
            }
        }
        // ACK y respuestas de otras celulas, y cualquier otro codigo: no son para mi
    }

    // PROCESAMIENTO y FIN del evento: ejecuto el gen y difundo la respuesta
    public static void atender(String[] p) {
        String servicio = Protocolo.servicioDe(p[Protocolo.CODIGO]);
        String folio = p[Protocolo.FOLIO];
        String origen = p[Protocolo.ORIGEN];

        GenCargado g = gen(servicio);
        if (g == null) {
            System.out.println("   el gen " + servicio + " se dio de baja antes de procesar " + folio);
            return;
        }
        String resultado;
        try {
            double a = Double.parseDouble(p[Protocolo.DATO1]);
            double b = Double.parseDouble(p[Protocolo.DATO2]);
            resultado = "" + g.gen.ejecutar(a, b);
        } catch (Exception e) {
            resultado = "ERROR: " + e.getMessage();
        }
        String respuesta = Protocolo.armar(servicio + "_RES", miId, folio, resultado, g.gen.version());
        enviar(respuesta);
        System.out.println("   RESPONDI: " + respuesta);
        Historial.guardar(archivoCsv, folio + "," + origen + "," + p[Protocolo.DATO1] + ","
                + Protocolo.simbolo(servicio) + "," + p[Protocolo.DATO2] + "," + resultado
                + "," + servicio + " " + g.gen.version());
    }

    // ---------------- Genes activos ----------------

    public static synchronized boolean tengoGen(String servicio) {
        return genes.containsKey(servicio);
    }

    public static synchronized GenCargado gen(String servicio) {
        return genes.get(servicio);
    }

    // Lo que anuncio en mi latido: "SUM:v1:SUM-v1.jar,MUL:v1:MUL-v1.jar" o "-"
    public static synchronized String genesTexto() {
        String texto = "";
        for (String servicio : genes.keySet()) {
            GenCargado g = genes.get(servicio);
            if (!texto.equals("")) {
                texto = texto + ",";
            }
            texto = texto + servicio + ":" + g.gen.version() + ":" + g.archivo;
        }
        if (texto.equals("")) {
            return "-";
        }
        return texto;
    }

    // Alta: carga el gen del disco y lo activa. Devuelve "OK: ..." o "ERROR: ..."
    public static synchronized String alta(String archivo, String sha) {
        try {
            GenCargado g = CargadorGenes.cargar(archivo, sha);
            String servicio = g.gen.codigo();
            if (genes.containsKey(servicio)) {
                CargadorGenes.descargar(g);
                return "ERROR: ya tengo activo el gen " + servicio + " (para cambiarlo use Modificar)";
            }
            genes.put(servicio, g);
            System.out.println("   4. ACTIVADO: ahora atiendo " + servicio + "_REQ");
            return "OK: alta de " + servicio + " " + g.gen.version() + " desde " + archivo
                    + " (sha256 " + comun.Sha.corto(g.sha) + ")";
        } catch (Exception e) {
            return "ERROR: " + e.getMessage();
        }
    }

    public static synchronized String baja(String servicio) {
        GenCargado g = genes.remove(servicio);
        if (g == null) {
            return "ERROR: no tengo activo el gen " + servicio;
        }
        CargadorGenes.descargar(g);
        System.out.println("   DESACTIVADO: ya no atiendo " + servicio + "_REQ");
        return "OK: baja de " + servicio + " " + g.gen.version();
    }

    // Modificar: sustituye el gen activo de un servicio por el de otro archivo
    public static synchronized String modificar(String archivo, String sha) {
        try {
            GenCargado nuevo = CargadorGenes.cargar(archivo, sha);
            String servicio = nuevo.gen.codigo();
            GenCargado viejo = genes.get(servicio);
            if (viejo == null) {
                CargadorGenes.descargar(nuevo);
                return "ERROR: no tengo activo el gen " + servicio + " (para instalarlo use Alta)";
            }
            // El cambio es de un solo paso: en ningun momento me quedo sin el servicio
            genes.put(servicio, nuevo);
            CargadorGenes.descargar(viejo);
            System.out.println("   4. ACTIVADO: " + servicio + " paso de " + viejo.gen.version()
                    + " a " + nuevo.gen.version());
            return "OK: " + servicio + " modificado de " + viejo.gen.version() + " a "
                    + nuevo.gen.version() + " (" + archivo + ", sha256 " + comun.Sha.corto(nuevo.sha) + ")";
        } catch (Exception e) {
            return "ERROR: " + e.getMessage();
        }
    }

    // GEN_ALTA|id|gestor1|folio|huella|cel1-1|SUM-v1.jar|<sha256>
    // GEN_BAJA|id|gestor1|folio|huella|cel1-1|SUM
    // GEN_MOD |id|gestor1|folio|huella|cel1-1|SUM-v2.jar|<sha256>
    // CEL_CTRL|id|gestor1|folio|huella|cel1-1|SILENCIAR o REANUDAR o MATAR
    public static void administrar(String[] p) {
        String codigo = p[Protocolo.CODIGO];
        String folio = p[Protocolo.FOLIO];
        System.out.println("[GESTOR " + folio + "] " + codigo + " " + p[Protocolo.DATO2]
                + " (ordenado por " + p[Protocolo.ORIGEN] + ")");
        String resultado;

        if (codigo.equals(Protocolo.GEN_ALTA)) {
            resultado = alta(p[Protocolo.DATO2], p[Protocolo.DATO3]);
        } else if (codigo.equals(Protocolo.GEN_BAJA)) {
            resultado = baja(p[Protocolo.DATO2]);
        } else if (codigo.equals(Protocolo.GEN_MOD)) {
            resultado = modificar(p[Protocolo.DATO2], p[Protocolo.DATO3]);
        } else {
            String orden = p[Protocolo.DATO2];
            if (orden.equals("SILENCIAR")) {
                silenciada = true;
                resultado = "OK: silenciada (sigue latiendo pero no manda ACK)";
            } else if (orden.equals("REANUDAR")) {
                silenciada = false;
                resultado = "OK: reanudada";
            } else if (orden.equals("MATAR")) {
                System.out.println("   El gestor ordeno terminar esta celula (prueba de falla).");
                System.exit(0);
                return;
            } else {
                resultado = "ERROR: orden desconocida " + orden;
            }
        }
        System.out.println("   " + resultado);
        enviar(Protocolo.armar(Protocolo.GEN_RES, miId, folio, resultado));
        mandarLatido(); // para que la topologia de todos refleje el cambio de inmediato
    }

    // ---------------- Latido ----------------

    // CEL_LATIDO|id|cel1-1|-|cel1-1#3fa2|SERVER|SUM:v1:SUM-v1.jar|ACTIVA|SUM=4@1731700000000
    public static void mandarLatido() {
        String estado = silenciada ? "SILENCIADA" : "ACTIVA";
        // Yo no recibo mis propios mensajes, asi que me anoto sola en mi topologia
        topo.anotarCelula(miId, Protocolo.instancia(miId), "SERVER", miNodo, genesTexto(), estado);
        enviar(Protocolo.armar(Protocolo.CEL_LATIDO, miId, "-", "SERVER", genesTexto(), estado,
                topo.nivelesTexto()));
    }

    public static void latir() {
        while (true) {
            mandarLatido();
            try {
                Thread.sleep(Config.LATIDO);
            } catch (InterruptedException e) {
            }
        }
    }

    // ---------------- Autorrecuperacion ----------------
    //
    // Cada celula revisa, una vez por segundo, los servicios de los que tiene gen:
    //
    //   vivas = celulas que estan latiendo con ese gen activo (contandome a mi)
    //   nivel = nivel requerido de ese servicio (lo fija el gestor, viaja en los latidos)
    //
    // Si vivas < nivel, falta capacidad. Para que no clonen todas a la vez (eso
    // seria el "cancer"), las reglas son:
    //   1. Solo clona la celula viva con el id MENOR de ese servicio. Todas ven la
    //      misma lista, asi que todas saben quien es sin preguntarse. Si esa
    //      celula muere, la siguiente toma su lugar.
    //   2. El deficit debe verse en dos revisiones seguidas (no reaccionar a un parpadeo).
    //   3. Un clon a la vez: no lanzo otro hasta ver latir al anterior.
    //   4. Una celula recien nacida observa unos segundos antes de decidir.
    //   5. Cada celula puede generar un maximo de clones en toda su vida.
    //   6. En cuanto vivas >= nivel, nadie clona.
    public static void vigilar() {
        while (true) {
            try {
                Thread.sleep(1000);
            } catch (InterruptedException e) {
            }
            try {
                revisar();
            } catch (Exception e) {
                System.out.println("Error al vigilar: " + e);
            }
        }
    }

    public static void revisar() {
        long ahora = System.currentTimeMillis();

        // DETECCION: quien dejo de latir
        for (Topologia.Celula caida : topo.limpiar()) {
            for (String servicio : caida.genes.keySet()) {
                if (tengoGen(servicio)) {
                    System.out.println("[FALLA] " + caida.id + " dejo de latir. Quedan "
                            + topo.conGen(servicio).size() + " de " + topo.nivel(servicio)
                            + " celulas de " + servicio);
                }
            }
        }
        topo.tomarNovedades(); // la celula no las muestra

        // Eventos que nunca se confirmaron (no juntaron su minimo de ACK): se olvidan
        synchronized (CelulaServidor.class) {
            for (String folio : new ArrayList<>(horaPendiente.keySet())) {
                if (ahora - horaPendiente.get(folio) > 10000) {
                    pendientes.remove(folio);
                    horaPendiente.remove(folio);
                    System.out.println("[EVENTO " + folio + "] nunca se confirmo: lo descarto sin procesar");
                }
            }
        }

        if (ahora - inicio < Config.OBSERVACION) {
            return; // regla 4
        }

        // Regla 3: si lance un clon, espero a verlo latir
        if (clonEsperado != null) {
            if (topo.celula(clonEsperado) != null) {
                System.out.println("[CLON] " + clonEsperado + " ya esta latiendo");
                clonEsperado = null;
            } else if (ahora - clonDesde > Config.ESPERA_CLON) {
                System.out.println("[CLON] " + clonEsperado + " nunca aparecio");
                clonEsperado = null;
            } else {
                return;
            }
        }

        List<String> misServicios;
        synchronized (CelulaServidor.class) {
            misServicios = new ArrayList<>(genes.keySet());
        }
        Set<String> faltaAhora = new HashSet<>();

        for (String servicio : misServicios) {
            List<Topologia.Celula> vivas = topo.conGen(servicio);
            int nivel = topo.nivel(servicio);
            if (vivas.size() >= nivel) {
                if (faltabaAntes.contains(servicio)) {
                    // regla 6
                    System.out.println("[OK] " + servicio + " recupero su nivel: " + vivas.size()
                            + " de " + nivel + ". Se detiene la clonacion.");
                }
                continue;
            }
            faltaAhora.add(servicio);
            if (!faltabaAntes.contains(servicio)) {
                continue; // regla 2: lo confirmo en la siguiente revision
            }
            String responsable = vivas.get(0).id; // regla 1: la lista viene ordenada por id
            if (!responsable.equals(miId)) {
                System.out.println("[DEFICIT] " + servicio + ": " + vivas.size() + " de " + nivel
                        + ". Le toca clonar a " + responsable + ", no a mi.");
                continue;
            }
            if (clonesLanzados >= Config.MAX_CLONES) {
                if (!aviseLimite) {
                    System.out.println("[LIMITE] ya genere " + clonesLanzados
                            + " clones, mi maximo. No clono mas.");
                    aviseLimite = true;
                }
                continue;
            }
            System.out.println("[DEFICIT] " + servicio + ": " + vivas.size() + " de " + nivel
                    + ". Soy la de id menor: me toca clonar.");
            clonar(servicio);
            break; // un clon a la vez
        }
        faltabaAntes = faltaAhora;
    }

    // Lanza un proceso nuevo con el mismo programa base y le hereda el gen
    public static void clonar(String servicio) {
        GenCargado g = gen(servicio);
        if (g == null) {
            return;
        }

        // Donde nace: en el nodo vivo que menos celulas de este servicio tenga.
        // Normalmente es justo el nodo que se quedo sin la celula que fallo.
        String nodoDestino = miNodo;
        String direccion = contacto;
        // Si hay empate, en el nodo que tenga menos celulas en total (para repartir la carga).
        int menos = Integer.MAX_VALUE;
        for (Topologia.Nodo n : topo.nodos()) {
            int cuantas = 0;
            for (Topologia.Celula c : topo.conGen(servicio)) {
                if (c.nodo.equals(n.id)) {
                    cuantas++;
                }
            }
            // El servicio pesa mucho mas que el total: el total solo desempata
            cuantas = cuantas * 1000 + topo.deNodo(n.id).size();
            if (cuantas < menos) {
                menos = cuantas;
                nodoDestino = n.id;
                direccion = n.id.equals(miNodo) ? contacto : n.direccion;
            }
        }

        String idClon = "clon-" + String.format("%04x", azar.nextInt(65536));
        String genHeredado = g.archivo + "@" + g.sha;
        String classpath = System.getProperty("java.class.path");
        boolean windows = System.getProperty("os.name").toLowerCase().contains("win");
        // Si el sistema se lanzo desde el Panel de Control, el clon tambien escribe
        // a logs/ y se registra ahi para que el panel lo muestre. Si se lanzo con
        // iniciar.ps1, en Windows el clon abre su propia consola, como las demas.
        boolean conPanel = System.getenv("ADSOA_PANEL") != null || !windows;

        try {
            ProcessBuilder pb;
            List<String> comando = new ArrayList<>();
            if (conPanel) {
                comando.add(comun.RegistroProcesos.java(false));
                comando.add("-cp");
                comando.add(classpath);
                comando.add("servidor.CelulaServidor");
                comando.add(idClon);
                comando.add(direccion);
                comando.add(genHeredado);
                comun.RegistroProcesos.CARPETA.mkdirs();
                pb = new ProcessBuilder(comando);
                pb.redirectErrorStream(true);
                pb.redirectOutput(new File(comun.RegistroProcesos.CARPETA, idClon + ".log"));
            } else {
                // "start" abre una consola nueva con ese titulo, para poder verlo
                pb = new ProcessBuilder("cmd", "/c", "start", idClon + " (clon de " + miId + ")",
                        "java", "-cp", classpath, "servidor.CelulaServidor", idClon, direccion, genHeredado);
            }
            Process proceso = pb.start();
            if (conPanel) {
                comun.RegistroProcesos.escribir(idClon, "CLON", comun.RegistroProcesos.puertoDe(direccion),
                        miId, proceso.pid(), comando);
            }
            clonesLanzados++;
            clonEsperado = idClon;
            clonDesde = System.currentTimeMillis();
            System.out.println("[CLON] lance " + idClon + " en " + nodoDestino + " (" + direccion
                    + ") con el gen " + g.archivo + ". Clones que he generado: " + clonesLanzados
                    + " de " + Config.MAX_CLONES);
        } catch (Exception e) {
            System.out.println("[CLON] no pude lanzar el clon: " + e);
        }
    }
}
