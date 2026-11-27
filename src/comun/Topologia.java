package comun;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

// Lo que UN proceso sabe del sistema: que nodos hay, que celulas hay y que
// genes tiene activos cada una.
//
// Nadie reparte esta informacion. Cada celula y cada nodo difunde un "latido"
// por el Campo de Datos cada segundo, y cada proceso arma su propia copia de
// la topologia con los latidos que ve pasar. Si alguien deja de latir, cada
// quien lo da por caido por su cuenta. Por eso no hay registro central: la
// celula servidor, la GUI y el gestor usan esta misma clase.
public class Topologia {

    public static class Celula {
        public String id;
        public String instancia;  // id#sesion: cambia si el proceso se reinicia
        public String tipo;       // SERVER, GUI o GESTOR
        public String nodo;       // nodo al que esta conectada (sale de su huella)
        public String estado;     // ACTIVA o SILENCIADA
        public Map<String, String> genes = new TreeMap<>();    // SUM -> v1
        public Map<String, String> archivos = new TreeMap<>(); // SUM -> SUM-v1.jar
        public long visto;        // cuando llego su ultimo latido

        public boolean tieneGen(String codigo) {
            return genes.containsKey(codigo);
        }

        // "SUM v1, MUL v1" o "(sin genes)"
        public String genesTexto() {
            if (genes.isEmpty()) {
                return "(sin genes)";
            }
            String texto = "";
            for (String g : genes.keySet()) {
                if (!texto.equals("")) {
                    texto = texto + ", ";
                }
                texto = texto + g + " " + genes.get(g);
            }
            return texto;
        }
    }

    public static class Nodo {
        public String id;
        public String direccion;  // host:puerto donde escucha
        public List<String> vecinos = new ArrayList<>();
        public int celulas;
        public long visto;
    }

    private Map<String, Celula> celulas = new TreeMap<>();
    private Map<String, Nodo> nodos = new TreeMap<>();

    // Nivel requerido de cada servicio: cuantas celulas deben tenerlo activo.
    // Lo fija el administrador desde el gestor y viaja dentro de los latidos,
    // asi que una celula nueva lo aprende sola. La "version" es la hora en que
    // se fijo: si llegan dos valores distintos, gana el mas reciente.
    private Map<String, Integer> nivel = new TreeMap<>();
    private Map<String, Long> versionNivel = new TreeMap<>();

    // Cambios que he notado (alguien aparecio, alguien se cayo). Quien use la
    // topologia los recoge con tomarNovedades() para mostrarlos.
    private List<String> novedades = new ArrayList<>();

    // Recibe cualquier mensaje. Si era de topologia lo aprovecha y devuelve true.
    public synchronized boolean procesar(String[] p) {
        String codigo = p[Protocolo.CODIGO];

        if (codigo.equals(Protocolo.CEL_LATIDO) && p.length > Protocolo.DATO4) {
            String huella = p[Protocolo.HUELLA];
            anotarCelula(p[Protocolo.ORIGEN], Protocolo.inicioDeHuella(huella), p[Protocolo.DATO1],
                    Protocolo.nodoDeEntrada(huella), p[Protocolo.DATO2], p[Protocolo.DATO3]);
            aprenderNiveles(p[Protocolo.DATO4]);
            return true;
        }

        if (codigo.equals(Protocolo.NOD_LATIDO) && p.length > Protocolo.DATO3) {
            Nodo n = nodos.get(p[Protocolo.ORIGEN]);
            if (n == null) {
                n = new Nodo();
                n.id = p[Protocolo.ORIGEN];
                nodos.put(n.id, n);
                novedades.add("Nodo " + n.id + " aparecio");
            }
            n.direccion = p[Protocolo.DATO1];
            n.vecinos.clear();
            if (!p[Protocolo.DATO2].equals("-")) {
                for (String v : p[Protocolo.DATO2].split(",")) {
                    n.vecinos.add(v);
                }
            }
            n.celulas = Integer.parseInt(p[Protocolo.DATO3]);
            n.visto = System.currentTimeMillis();
            return true;
        }

        if (codigo.equals(Protocolo.SRV_NIVEL) && p.length > Protocolo.DATO3) {
            adoptarNivel(p[Protocolo.DATO1], Integer.parseInt(p[Protocolo.DATO2]),
                    Long.parseLong(p[Protocolo.DATO3]));
            return true;
        }
        return false;
    }

    // genes llega como "SUM:v1:SUM-v1.jar,MUL:v1:MUL-v1.jar" o "-"
    public synchronized void anotarCelula(String id, String instancia, String tipo, String nodo,
            String genes, String estado) {
        Celula c = celulas.get(id);
        if (c == null) {
            c = new Celula();
            c.id = id;
            celulas.put(id, c);
            novedades.add("Celula " + id + " (" + tipo + ") aparecio en " + nodo);
        }
        String antes = c.genesTexto();
        c.instancia = instancia;
        c.tipo = tipo;
        c.nodo = nodo;
        c.estado = estado;
        c.genes.clear();
        c.archivos.clear();
        if (!genes.equals("-")) {
            for (String g : genes.split(",")) {
                String[] partes = g.split(":");
                c.genes.put(partes[0], partes[1]);
                c.archivos.put(partes[0], partes[2]);
            }
        }
        c.visto = System.currentTimeMillis();
        if (!antes.equals(c.genesTexto()) && c.tipo.equals("SERVER")) {
            novedades.add("Celula " + id + " ahora tiene: " + c.genesTexto());
        }
    }

    // Quita a los que llevan demasiado sin latir. Devuelve las celulas que se cayeron.
    public synchronized List<Celula> limpiar() {
        long ahora = System.currentTimeMillis();
        List<Celula> caidas = new ArrayList<>();
        for (Celula c : new ArrayList<>(celulas.values())) {
            if (ahora - c.visto > Config.VIDA) {
                celulas.remove(c.id);
                caidas.add(c);
                novedades.add("Celula " + c.id + " dejo de latir (tenia: " + c.genesTexto() + ")");
            }
        }
        for (Nodo n : new ArrayList<>(nodos.values())) {
            if (ahora - n.visto > Config.VIDA) {
                nodos.remove(n.id);
                novedades.add("Nodo " + n.id + " dejo de latir");
            }
        }
        return caidas;
    }

    // ---------------- Consultas ----------------

    public synchronized List<Celula> celulas() {
        return new ArrayList<>(celulas.values());
    }

    public synchronized List<Nodo> nodos() {
        return new ArrayList<>(nodos.values());
    }

    public synchronized Celula celula(String id) {
        return celulas.get(id);
    }

    public synchronized Nodo nodo(String id) {
        return nodos.get(id);
    }

    // Celulas vivas que tienen activo ese gen, ordenadas por id
    public synchronized List<Celula> conGen(String codigo) {
        List<Celula> lista = new ArrayList<>();
        for (Celula c : celulas.values()) {
            if (c.tieneGen(codigo)) {
                lista.add(c);
            }
        }
        return lista;
    }

    public synchronized List<Celula> deNodo(String nodo) {
        List<Celula> lista = new ArrayList<>();
        for (Celula c : celulas.values()) {
            if (c.nodo.equals(nodo)) {
                lista.add(c);
            }
        }
        return lista;
    }

    // Todos los servicios de los que se sabe algo (alguien los tiene o tienen nivel)
    public synchronized List<String> servicios() {
        TreeMap<String, Boolean> todos = new TreeMap<>();
        for (Celula c : celulas.values()) {
            for (String g : c.genes.keySet()) {
                todos.put(g, true);
            }
        }
        for (String g : nivel.keySet()) {
            todos.put(g, true);
        }
        return new ArrayList<>(todos.keySet());
    }

    public synchronized List<String> tomarNovedades() {
        List<String> copia = new ArrayList<>(novedades);
        novedades.clear();
        return copia;
    }

    // ---------------- Nivel requerido ----------------

    // 0 si nadie lo ha fijado
    public synchronized int nivel(String codigo) {
        Integer n = nivel.get(codigo);
        if (n == null) {
            return 0;
        }
        return n;
    }

    // Me quedo con el valor solo si es mas reciente que el que tengo
    public synchronized void adoptarNivel(String codigo, int valor, long version) {
        Long actual = versionNivel.get(codigo);
        if (actual == null || version > actual) {
            Integer anterior = nivel.get(codigo);
            nivel.put(codigo, valor);
            versionNivel.put(codigo, version);
            if (anterior == null || anterior != valor) {
                novedades.add("Nivel requerido de " + codigo + " = " + valor);
            }
        }
    }

    // Lo que mando en mi latido: "SUM=4@1731700000000,MUL=4@1731700000100" o "-"
    public synchronized String nivelesTexto() {
        String texto = "";
        for (String codigo : nivel.keySet()) {
            if (!texto.equals("")) {
                texto = texto + ",";
            }
            texto = texto + codigo + "=" + nivel.get(codigo) + "@" + versionNivel.get(codigo);
        }
        if (texto.equals("")) {
            return "-";
        }
        return texto;
    }

    private void aprenderNiveles(String texto) {
        if (texto.equals("-")) {
            return;
        }
        for (String parte : texto.split(",")) {
            String codigo = parte.split("=")[0];
            String resto = parte.split("=")[1];
            adoptarNivel(codigo, Integer.parseInt(resto.split("@")[0]), Long.parseLong(resto.split("@")[1]));
        }
    }
}
