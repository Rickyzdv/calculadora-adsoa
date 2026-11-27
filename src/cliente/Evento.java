package cliente;

import java.util.ArrayList;
import java.util.List;

// Un EVENTO es una operacion completa pedida por esta GUI, de principio a fin.
// Se identifica por su FOLIO y pasa por estas etapas:
//
//   INICIADO      la GUI difundio la solicitud (X_REQ) con un folio nuevo
//   CONFIRMADO    llegaron al menos Min. # de ACK: la GUI difunde X_CNF
//   FINALIZADO    llego la primera respuesta (X_RES) con ese folio
//
// o termina mal:
//
//   RECHAZADO     se cerro la ventana de espera sin juntar el minimo de ACK
//   SIN RESPUESTA se confirmo pero nadie respondio a tiempo
public class Evento {

    public String folio;
    public String servicio;
    public String operacion;      // "5.0 + 3.0"
    public String estado = "INICIADO";
    public int minAck;            // el minimo vigente cuando se creo

    public List<String> esperadas = new ArrayList<>();   // celulas que, segun la topologia, deberian contestar
    public List<String> acks = new ArrayList<>();        // celulas que mandaron ACK
    public List<String> huellasAck = new ArrayList<>();  // por donde llego cada ACK
    public boolean ventanaCerrada = false;

    public String resultado = "";
    public String atendio = "";
    public String huellaRespuesta = "";
    public int coinciden = 0;     // respuestas adicionales con el mismo resultado
    public int difieren = 0;      // respuestas adicionales con otro resultado

    // Las que debian contestar y no lo hicieron
    public List<String> ausentes() {
        List<String> lista = new ArrayList<>();
        for (String c : esperadas) {
            if (!acks.contains(c)) {
                lista.add(c);
            }
        }
        return lista;
    }

    public String acksTexto() {
        return acks.size() + "/" + esperadas.size() + " (min " + minAck + ")";
    }
}
