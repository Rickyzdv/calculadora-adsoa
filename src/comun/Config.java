package comun;

import java.io.FileInputStream;
import java.util.Properties;

// Valores configurables del sistema. Se leen de adsoa.properties (si existe);
// si no, se usan los valores por omision de aqui.
public class Config {

    private static Properties p = new Properties();

    static {
        try (FileInputStream f = new FileInputStream("adsoa.properties")) {
            p.load(f);
        } catch (Exception e) {
            // no hay archivo: valores por omision
        }
    }

    private static int numero(String clave, int omision) {
        try {
            return Integer.parseInt(p.getProperty(clave, "" + omision).trim());
        } catch (Exception e) {
            return omision;
        }
    }

    // --- Foliado ---
    public static int MIN_ACK = numero("min.ack", 2);               // Min. # de ACK para aceptar un evento
    public static int VENTANA_ACK = numero("ventana.ack.ms", 600);  // cuanto espera la GUI los ACK
    public static int TIEMPO_RESPUESTA = numero("tiempo.respuesta.ms", 5000);

    // --- Latidos y deteccion de fallas ---
    public static int LATIDO = numero("latido.ms", 1000);           // cada cuanto late una celula o nodo
    public static int VIDA = numero("vida.ms", 4000);               // sin latir este tiempo = se da por caida

    // --- Autorrecuperacion ---
    public static int OBSERVACION = numero("observacion.ms", 6000); // una celula nueva observa antes de decidir
    public static int ESPERA_CLON = numero("espera.clon.ms", 15000);// cuanto espero a que mi clon aparezca
    public static int MAX_CLONES = numero("max.clones", 5);         // clones que puede generar UNA celula en su vida

    // Direccion con la que un nodo se anuncia a los demas. Vacio = la detecta solo.
    public static String HOST_NODO = p.getProperty("nodo.host", "").trim();
}
