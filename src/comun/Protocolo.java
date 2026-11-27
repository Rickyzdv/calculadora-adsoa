package comun;

import java.util.Random;

// Todo lo que los nodos y las celulas necesitan acordar sobre los mensajes.
//
// Formato de un mensaje (campos separados por |):
//
//   CODIGO | ID_MENSAJE | ORIGEN | FOLIO | HUELLA | DATOS...
//
//   CODIGO      Codigo de Contenido: que es este mensaje (SUM_REQ, SUM_ACK, CEL_LATIDO...)
//   ID_MENSAJE  identificador unico de ESTE mensaje. Los nodos lo usan para no ciclar.
//   ORIGEN      quien lo genero (gui1, cel1-2, nodo3, gestor1)
//   FOLIO       identificador del EVENTO al que pertenece. Todos los mensajes de una
//               misma operacion (solicitud, ACK, confirmacion y respuesta) llevan el
//               mismo folio. Los mensajes que no son de un evento llevan "-".
//   HUELLA      de donde viene y por donde ha pasado: empieza con la instancia que
//               lo genero (gui1#3fa2) y cada nodo que lo retransmite se agrega al
//               final (gui1#3fa2>nodo1>nodo3).
//
// Un evento completo (una suma pedida por gui1):
//
//   SUM_REQ|gui1-3fa2-7|gui1|gui1-3fa2-7|gui1#3fa2|5.0|3.0          inicio
//   SUM_ACK|cel2-1-91bc-4|cel2-1|gui1-3fa2-7|cel2-1#91bc            confirmacion (una por celula)
//   SUM_CNF|gui1-3fa2-8|gui1|gui1-3fa2-7|gui1#3fa2|3                se alcanzo el minimo de ACK
//   SUM_RES|cel2-1-91bc-5|cel2-1|gui1-3fa2-7|cel2-1#91bc|8.0|v1     procesamiento y fin
public class Protocolo {

    // Posicion de cada campo al hacer separar()
    public static final int CODIGO = 0;
    public static final int ID_MENSAJE = 1;
    public static final int ORIGEN = 2;
    public static final int FOLIO = 3;
    public static final int HUELLA = 4;
    public static final int DATO1 = 5;
    public static final int DATO2 = 6;
    public static final int DATO3 = 7;
    public static final int DATO4 = 8;

    // Codigos de Contenido de control (no son de ningun servicio de la calculadora)
    public static final String CEL_LATIDO = "CEL_LATIDO"; // "sigo viva y tengo estos genes"
    public static final String NOD_LATIDO = "NOD_LATIDO"; // "sigo vivo y tengo estos vecinos"
    public static final String GEN_ALTA = "GEN_ALTA";     // gestor: instala un gen en una celula
    public static final String GEN_BAJA = "GEN_BAJA";     // gestor: retira un gen
    public static final String GEN_MOD = "GEN_MOD";       // gestor: sustituye un gen por otra version
    public static final String GEN_RES = "GEN_RES";       // la celula contesta como le fue
    public static final String SRV_NIVEL = "SRV_NIVEL";   // nivel requerido de un servicio
    public static final String CEL_CTRL = "CEL_CTRL";     // pruebas: silenciar o matar una celula

    // Sesion: 4 caracteres al azar que se eligen al arrancar el proceso.
    // Sirve para que si gui1 se cierra y se vuelve a abrir, sus mensajes
    // no repitan los IDs de la vez anterior (el contador vuelve a empezar en 1).
    private static String sesion = String.format("%04x", new Random().nextInt(65536));
    private static int contador = 0;

    // ID unico sin que nadie lo reparta: quien soy + mi sesion + mi contador.
    // Ejemplo: gui1-3fa2-7
    public static synchronized String nuevoId(String origen) {
        contador++;
        return origen + "-" + sesion + "-" + contador;
    }

    // Con lo que empieza la huella de todo mensaje que genero. Ejemplo: gui1#3fa2
    // Identifica a ESTA instancia del proceso, no solo su nombre.
    public static String instancia(String origen) {
        return origen + "#" + sesion;
    }

    // Arma un mensaje completo con un ID nuevo. Si folio es null, el mensaje
    // inicia un evento y su folio es su propio ID.
    public static String armar(String codigo, String origen, String folio, String... datos) {
        if (esLatido(codigo)) {
            // Los latidos llevan su propia numeracion (gui1-3fa2-L15) para que los
            // folios de los eventos salgan seguidos: 1, 2, 3...
            return armarConId(codigo, origen + "-" + sesion + "-L" + nuevoLatido(), origen, folio, datos);
        }
        return armarConId(codigo, nuevoId(origen), origen, folio, datos);
    }

    private static int contadorLatidos = 0;

    private static synchronized int nuevoLatido() {
        contadorLatidos++;
        return contadorLatidos;
    }

    public static String armarConId(String codigo, String id, String origen, String folio, String... datos) {
        if (folio == null) {
            folio = id;
        }
        String mensaje = codigo + "|" + id + "|" + origen + "|" + folio + "|" + instancia(origen);
        for (String d : datos) {
            mensaje = mensaje + "|" + d;
        }
        return mensaje;
    }

    // El -1 es para no perder campos vacios al final
    public static String[] separar(String mensaje) {
        return mensaje.split("\\|", -1);
    }

    // SUM_REQ -> SUM
    public static String servicioDe(String codigo) {
        int guion = codigo.lastIndexOf('_');
        if (guion < 0) {
            return codigo;
        }
        return codigo.substring(0, guion);
    }

    public static boolean esSolicitud(String codigo) {
        return codigo.endsWith("_REQ");
    }

    public static boolean esAck(String codigo) {
        return codigo.endsWith("_ACK");
    }

    public static boolean esConfirmacion(String codigo) {
        return codigo.endsWith("_CNF");
    }

    public static boolean esRespuesta(String codigo) {
        return codigo.endsWith("_RES");
    }

    public static boolean esLatido(String codigo) {
        return codigo.equals(CEL_LATIDO) || codigo.equals(NOD_LATIDO);
    }

    // gui1#3fa2>nodo1>nodo3 -> gui1#3fa2  (quien lo genero)
    public static String inicioDeHuella(String huella) {
        return huella.split(">")[0];
    }

    // gui1#3fa2>nodo1>nodo3 -> nodo1  (el nodo por el que entro al Campo de Datos)
    public static String nodoDeEntrada(String huella) {
        String[] pasos = huella.split(">");
        if (pasos.length < 2) {
            return "?";
        }
        return pasos[1];
    }

    // SUM -> "+", SUB -> "-", etc. Solo para mostrarlo bonito en pantalla.
    public static String simbolo(String servicio) {
        switch (servicio) {
            case "SUM":
                return "+";
            case "SUB":
                return "-";
            case "MUL":
                return "*";
            case "DIV":
                return "/";
            case "POW":
                return "^";
            default:
                return servicio;
        }
    }
}
