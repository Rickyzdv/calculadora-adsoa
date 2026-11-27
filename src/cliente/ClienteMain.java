package cliente;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.net.Socket;
import java.util.LinkedHashMap;
import java.util.Map;

import comun.Config;
import comun.Historial;
import comun.Protocolo;
import comun.Topologia;
import javafx.application.Application;

// Celula cliente (GUI). La parte de red; la ventana vive en VentanaGUI.
//
// Uso:
//   java --module-path <javafx>/lib --add-modules javafx.controls -cp out cliente.ClienteMain gui1 5001
//
// PROTOCOLO DE FOLIADO, visto desde la GUI:
//   1. Genera un folio y difunde la solicitud (X_REQ).            -> INICIADO
//   2. Junta los X_ACK que traen ESE folio. Al llegar al Min. # de ACK
//      difunde la confirmacion (X_CNF).                           -> CONFIRMADO
//   3. La primera X_RES con ese folio es el resultado.            -> FINALIZADO
//      Las demas respuestas del mismo folio se comparan con la primera.
//
// Todo mensaje cuyo folio no sea de esta GUI se ignora: no se muestra.
public class ClienteMain {

    public static String miId = "gui1";
    public static String contacto = "5001";
    public static String archivo;
    public static PrintWriter salida;
    public static VentanaGUI ventana;

    public static Topologia topo = new Topologia();

    // Mis eventos: folio -> evento. Solo existen aqui los folios que YO genere.
    public static Map<String, Evento> eventos = new LinkedHashMap<>();

    public static int minAck = Config.MIN_ACK; // se puede cambiar desde la ventana
    public static int ajenos = 0;              // mensajes de eventos de otras GUI que ignore

    public static void main(String[] args) {
        if (args.length > 0) {
            miId = args[0];
        }
        if (args.length > 1) {
            contacto = args[1];
        }
        archivo = "datos/historial_" + miId + ".csv";

        // En JavaFX no creamos la ventana nosotros: le pedimos a JavaFX que arranque
        // y el llama a VentanaGUI.start(), que a su vez llama a conectar()
        Application.launch(VentanaGUI.class);
    }

    // La llama la ventana cuando ya esta lista
    public static void conectar(VentanaGUI v) throws Exception {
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

        salida.println("HELLO|GUI|" + miId);
        ventana.mostrarLinea(miId + " conectada al nodo en " + contacto);

        // Hilo que escucha todo lo que llega por broadcast
        Thread escucha = new Thread(() -> {
            try {
                String mensaje;
                while ((mensaje = entrada.readLine()) != null) {
                    try {
                        procesar(Protocolo.separar(mensaje));
                    } catch (Exception e) {
                        ventana.mostrarLinea("Mensaje que no pude procesar: " + mensaje);
                    }
                }
            } catch (Exception e) {
            }
            ventana.mostrarLinea("Se perdio la conexion con el nodo.");
        });
        escucha.setDaemon(true);
        escucha.start();

        // Hilo que late (para aparecer en la topologia) y da por caidas a las celulas mudas
        Thread latido = new Thread(() -> {
            while (true) {
                enviar(Protocolo.armar(Protocolo.CEL_LATIDO, miId, "-", "GUI", "-", "ACTIVA",
                        topo.nivelesTexto()));
                topo.limpiar();
                topo.tomarNovedades();
                try {
                    Thread.sleep(Config.LATIDO);
                } catch (InterruptedException e) {
                }
            }
        });
        latido.setDaemon(true);
        latido.start();
    }

    public static synchronized void enviar(String mensaje) {
        salida.println(mensaje);
    }

    public static synchronized void procesar(String[] p) {
        if (p.length < 5) {
            return;
        }
        if (topo.procesar(p)) {
            return; // latidos: solo actualizan mi copia de la topologia
        }
        String codigo = p[Protocolo.CODIGO];
        String folio = p[Protocolo.FOLIO];
        String origen = p[Protocolo.ORIGEN];

        // FILTRO POR FOLIO: si el folio no es de un evento mio, no es para mi
        Evento ev = eventos.get(folio);
        if (ev == null) {
            boolean deCalculadora = !codigo.startsWith("GEN_") && (Protocolo.esSolicitud(codigo)
                    || Protocolo.esAck(codigo) || Protocolo.esConfirmacion(codigo)
                    || Protocolo.esRespuesta(codigo));
            if (deCalculadora) {
                ajenos++;
                ventana.mostrarAjenos(ajenos);
            }
            return;
        }

        if (Protocolo.esAck(codigo) && codigo.equals(ev.servicio + "_ACK")) {
            if (ev.acks.contains(origen)) {
                return; // esa celula ya habia confirmado
            }
            ev.acks.add(origen);
            ev.huellasAck.add(p[Protocolo.HUELLA]);
            ventana.mostrarLinea("   <- " + codigo + " de " + origen + "  [" + ev.acks.size()
                    + " de " + ev.esperadas.size() + "]  huella: " + p[Protocolo.HUELLA]);

            // CONFIRMACION: en cuanto se junta el minimo, el evento es valido
            if (ev.estado.equals("INICIADO") && ev.acks.size() >= ev.minAck) {
                ev.estado = "CONFIRMADO";
                String cnf = Protocolo.armar(ev.servicio + "_CNF", miId, folio, "" + ev.acks.size());
                enviar(cnf);
                ventana.mostrarLinea("-> " + ev.servicio + "_CNF  minimo de ACK alcanzado ("
                        + ev.acks.size() + " >= " + ev.minAck + "): evento CONFIRMADO");
                esperarRespuesta(ev);
            }
            ventana.actualizarEvento(ev);

        } else if (Protocolo.esRespuesta(codigo) && codigo.equals(ev.servicio + "_RES")) {
            String resultado = p[Protocolo.DATO1];
            String version = p.length > Protocolo.DATO2 ? p[Protocolo.DATO2] : "";

            if (ev.estado.equals("CONFIRMADO")) {
                // FIN del evento: la primera respuesta es la que se muestra
                ev.estado = "FINALIZADO";
                ev.resultado = resultado;
                ev.atendio = origen + " (" + ev.servicio + " " + version + ")";
                ev.huellaRespuesta = p[Protocolo.HUELLA];
                ventana.mostrarLinea("<- " + codigo + " = " + resultado + "  de " + ev.atendio
                        + "  huella: " + p[Protocolo.HUELLA]);
                ventana.mostrarLinea("   evento " + folio + " FINALIZADO");
                ventana.mostrarResultado(resultado, ev.atendio);
                Historial.guardar(archivo, "RECIBIDO," + folio + "," + codigo + "," + origen + ","
                        + resultado + "," + ev.acks.size() + " ACK");

            } else if (ev.estado.equals("FINALIZADO")) {
                // Respuesta redundante de otra replica: sirve para verificar
                if (resultado.equals(ev.resultado)) {
                    ev.coinciden++;
                } else {
                    ev.difieren++;
                    ventana.mostrarLinea("   !! " + origen + " (" + version + ") respondio " + resultado
                            + ", distinto del primero (" + ev.resultado + ")");
                }
            }
            ventana.actualizarEvento(ev);
        }
    }

    // La ventana llama a esto cuando se aprieta "="
    public static synchronized void enviarOperacion(double a, String servicio, double b) {
        String folio = Protocolo.nuevoId(miId);

        Evento ev = new Evento();
        ev.folio = folio;
        ev.servicio = servicio;
        ev.operacion = a + " " + Protocolo.simbolo(servicio) + " " + b;
        ev.minAck = minAck;
        for (Topologia.Celula c : topo.conGen(servicio)) {
            ev.esperadas.add(c.id);
        }
        eventos.put(folio, ev);

        // INICIO del evento. El folio de una solicitud es su propio ID de mensaje.
        String solicitud = Protocolo.armarConId(servicio + "_REQ", folio, miId, null, "" + a, "" + b);
        enviar(solicitud);
        ventana.mostrarLinea("");
        ventana.mostrarLinea("-> " + solicitud);
        ventana.mostrarLinea("   evento INICIADO. Espero ACK de " + ev.esperadas.size()
                + " celula(s) con el gen " + servicio + "; minimo " + ev.minAck);
        ventana.agregarEvento(ev);
        Historial.guardar(archivo, "ENVIADO," + folio + "," + servicio + "_REQ," + a + "," + b);

        // Ventana de espera de ACK
        Thread espera = new Thread(() -> {
            try {
                Thread.sleep(Config.VENTANA_ACK);
            } catch (InterruptedException e) {
            }
            cerrarVentanaAck(ev);
        });
        espera.setDaemon(true);
        espera.start();
    }

    // Se acabo el tiempo para mandar ACK: reviso si alcanzo y quien falto
    public static synchronized void cerrarVentanaAck(Evento ev) {
        ev.ventanaCerrada = true;
        if (!ev.ausentes().isEmpty()) {
            ventana.mostrarLinea("   AUSENTES (no mandaron ACK): " + String.join(", ", ev.ausentes()));
        }
        if (ev.estado.equals("INICIADO")) {
            ev.estado = "RECHAZADO";
            ev.resultado = "solo " + ev.acks.size() + " ACK";
            ventana.mostrarLinea("!! evento " + ev.folio + " RECHAZADO: " + ev.acks.size()
                    + " ACK, se necesitaban " + ev.minAck + ". No se proceso.");
            ventana.mostrarResultado("rechazado", "llegaron " + ev.acks.size() + " ACK y el minimo es " + ev.minAck);
            Historial.guardar(archivo, "RECHAZADO," + ev.folio + "," + ev.acks.size() + " ACK de minimo " + ev.minAck);
        }
        ventana.actualizarEvento(ev);
    }

    private static void esperarRespuesta(Evento ev) {
        Thread espera = new Thread(() -> {
            try {
                Thread.sleep(Config.TIEMPO_RESPUESTA);
            } catch (InterruptedException e) {
            }
            synchronized (ClienteMain.class) {
                if (ev.estado.equals("CONFIRMADO")) {
                    ev.estado = "SIN RESPUESTA";
                    ventana.mostrarLinea("!! evento " + ev.folio + " confirmado pero SIN RESPUESTA");
                    ventana.mostrarResultado("sin respuesta", "el evento se confirmo pero nadie respondio");
                    ventana.actualizarEvento(ev);
                }
            }
        });
        espera.setDaemon(true);
        espera.start();
    }
}
