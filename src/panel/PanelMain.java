package panel;

import java.io.File;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import comun.RegistroProcesos;
import comun.RegistroProcesos.Proceso;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.Separator;
import javafx.scene.control.Spinner;
import javafx.scene.control.TextArea;
import javafx.scene.control.TreeCell;
import javafx.scene.control.TreeItem;
import javafx.scene.control.TreeView;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import javafx.util.Duration;

// Panel de Control: lanza, detiene y observa los procesos del sistema en una
// sola ventana, en vez de abrir una consola de PowerShell por cada uno.
//
// Uso:  .\panel.ps1
//
// Que es y que NO es:
//   - Es una herramienta de operacion, como los scripts iniciar.ps1 y detener.ps1.
//     Cada nodo, celula, GUI y gestor sigue siendo un proceso independiente del
//     sistema operativo, lanzado con el mismo comando de siempre.
//   - NO participa en el Campo de Datos: no se conecta a ningun nodo ni manda
//     mensajes. Lo que muestra lo saca de los archivos de logs/ y de preguntarle
//     al sistema operativo si cada proceso sigue vivo.
//   - Por eso cerrar el panel no detiene nada. Al volver a abrirlo, vuelve a
//     encontrar todos los procesos que siguen corriendo.
public class PanelMain extends Application {

    public static void main(String[] args) {
        launch(args);
    }

    // Lo que se sabe de cada proceso: id -> proceso (se relee de logs/ cada segundo)
    private Map<String, Proceso> procesos = new TreeMap<>();

    private TreeView<String> arbol = new TreeView<>();
    private TreeItem<String> raiz = new TreeItem<>("Sistema");
    private Map<String, TreeItem<String>> grupos = new HashMap<>();   // puerto -> grupo "Nodo N"
    private Map<String, TreeItem<String>> hojas = new HashMap<>();    // id -> hoja

    private BorderPane zonaConsolas = new BorderPane();
    private List<Consola> consolas = new ArrayList<>();
    private Label resumen = new Label();
    private Label estado = new Label("Listo.");
    private Spinner<Integer> selectorNodos = new Spinner<>(1, 9, 4);
    private CheckBox vacias = new CheckBox("Celulas vacias (sin despliegue)");
    private String mostrando = "";

    private static final String GRUPO = "Nodo ";

    @Override
    public void start(Stage stage) {
        RegistroProcesos.CARPETA.mkdirs();
        new File("datos").mkdirs();

        // ---------- BARRA SUPERIOR ----------
        Button iniciar = new Button("Iniciar sistema");
        iniciar.setStyle("-fx-font-weight: bold;");
        iniciar.setOnAction(e -> enHilo(() -> iniciarSistema()));
        Button detenerTodo = new Button("Detener todo");
        detenerTodo.setOnAction(e -> detenerTodo());
        selectorNodos.setPrefWidth(65);

        Button masNodo = new Button("+ Nodo");
        masNodo.setOnAction(e -> agregarNodo());
        Button masCelula = new Button("+ Celula");
        masCelula.setOnAction(e -> agregarCelula());
        Button masGui = new Button("+ GUI");
        masGui.setOnAction(e -> agregarGui());
        Button gestor = new Button("Abrir gestor");
        gestor.setOnAction(e -> abrirGestor());

        HBox barra = new HBox(8, iniciar, new Label("Nodos:"), selectorNodos, vacias, detenerTodo,
                new Separator(javafx.geometry.Orientation.VERTICAL),
                new Label("En el nodo seleccionado:"), masCelula, masGui,
                new Separator(javafx.geometry.Orientation.VERTICAL), masNodo, gestor);
        barra.setAlignment(Pos.CENTER_LEFT);
        barra.setPadding(new Insets(8, 10, 8, 10));
        barra.setStyle("-fx-background-color: #eceff1; -fx-border-color: #cfd8dc; -fx-border-width: 0 0 1 0;");

        // ---------- ARBOL DE PROCESOS ----------
        arbol.setRoot(raiz);
        arbol.setShowRoot(false);
        arbol.setCellFactory(t -> new CeldaProceso());
        arbol.getSelectionModel().selectedItemProperty().addListener((o, a, b) -> mostrarSeleccion());

        Button terminar = new Button("Terminar");
        terminar.setOnAction(e -> terminarSeleccion());
        Button reiniciar = new Button("Reiniciar");
        reiniciar.setOnAction(e -> reiniciarSeleccion());
        HBox accionesProceso = new HBox(6, terminar, reiniciar);
        Label ayuda = new Label("Clic en \"Nodo N\" para ver las consolas de ese nodo juntas; "
                + "clic en un proceso para ver solo la suya.");
        ayuda.setWrapText(true);
        ayuda.setStyle("-fx-font-size: 11px; -fx-text-fill: #607d8b;");

        resumen.setStyle("-fx-font-weight: bold;");
        VBox izquierda = new VBox(6, resumen, arbol, accionesProceso, ayuda);
        izquierda.setPadding(new Insets(8));
        izquierda.setPrefWidth(270);
        VBox.setVgrow(arbol, Priority.ALWAYS);

        // ---------- CONSOLAS ----------
        zonaConsolas.setPadding(new Insets(8, 8, 8, 0));
        zonaConsolas.setCenter(new Label("Inicia el sistema o selecciona un nodo."));

        // ---------- PIE ----------
        Label nota = new Label("El panel solo lanza y observa procesos: no forma parte del Campo de Datos. "
                + "Cerrarlo no detiene el sistema.");
        nota.setStyle("-fx-font-size: 11px; -fx-text-fill: #607d8b;");
        HBox pie = new HBox(20, estado, nota);
        pie.setPadding(new Insets(4, 10, 6, 10));

        BorderPane todo = new BorderPane();
        todo.setTop(barra);
        todo.setLeft(izquierda);
        todo.setCenter(zonaConsolas);
        todo.setBottom(pie);

        stage.setTitle("Panel de Control ADSOA");
        stage.setScene(new Scene(todo, 1380, 820));
        stage.show();

        // Cada segundo: releo los procesos; cada medio segundo: leo lo nuevo de las consolas visibles
        Timeline lista = new Timeline(new KeyFrame(Duration.seconds(1), e -> refrescarProcesos()));
        lista.setCycleCount(Timeline.INDEFINITE);
        lista.play();
        Timeline texto = new Timeline(new KeyFrame(Duration.millis(400), e -> {
            for (Consola c : consolas) {
                c.leerNuevo();
            }
        }));
        texto.setCycleCount(Timeline.INDEFINITE);
        texto.play();
        refrescarProcesos();
    }

    // ================= Lanzar procesos =================

    private List<String> comandoJava(boolean ventana) {
        List<String> c = new ArrayList<>();
        c.add(RegistroProcesos.java(ventana));
        String fx = System.getProperty("jdk.module.path");
        if (ventana && fx != null) {
            // Las ventanas JavaFX necesitan el mismo JavaFX con que corre el panel
            c.add("--module-path");
            c.add(fx);
            c.add("--add-modules");
            c.add("javafx.controls");
        }
        c.add("-cp");
        c.add(System.getProperty("java.class.path"));
        return c;
    }

    private void lanzar(String id, String tipo, String puerto, List<String> comando) {
        try {
            ProcessBuilder pb = new ProcessBuilder(comando);
            pb.environment().put("ADSOA_PANEL", "1"); // los clones de las celulas tambien se registran
            pb.redirectErrorStream(true);
            pb.redirectOutput(ProcessBuilder.Redirect.appendTo(new File(RegistroProcesos.CARPETA, id + ".log")));
            Process p = pb.start();
            RegistroProcesos.escribir(id, tipo, puerto, "panel", p.pid(), comando);
            avisar("Lance " + id);
        } catch (Exception e) {
            avisar("No pude lanzar " + id + ": " + e.getMessage());
        }
    }

    private void lanzarNodo(int n, String contacto) {
        List<String> c = comandoJava(false);
        c.add("nodo.NodoMain");
        c.add("nodo" + n);
        c.add("" + (5000 + n));
        if (contacto != null) {
            c.add(contacto);
        }
        lanzar("nodo" + n, "NODO", "" + (5000 + n), c);
    }

    private void lanzarCelula(String id, String puerto) {
        List<String> c = comandoJava(false);
        c.add("servidor.CelulaServidor");
        c.add(id);
        c.add(puerto);
        lanzar(id, "CELULA", puerto, c);
    }

    private void lanzarGui(String id, String puerto) {
        List<String> c = comandoJava(true);
        c.add("cliente.ClienteMain");
        c.add(id);
        c.add(puerto);
        lanzar(id, "GUI", puerto, c);
    }

    private void lanzarGestor(String id, String puerto, boolean desplegar) {
        List<String> c = comandoJava(true);
        c.add("gestor.GestorMain");
        c.add(id);
        c.add(puerto);
        if (desplegar) {
            c.add("--desplegar");
        }
        lanzar(id, "GESTOR", puerto, c);
    }

    // Lo mismo que iniciar.ps1: nodos, 4 celulas por nodo, una GUI por nodo y el gestor
    private void iniciarSistema() {
        if (!vivos().isEmpty()) {
            avisar("Ya hay procesos corriendo. Usa \"Detener todo\" antes de iniciar de nuevo.");
            return;
        }
        // Empiezo limpio: borro los registros y consolas de la vez anterior
        File[] viejos = RegistroProcesos.CARPETA.listFiles();
        if (viejos != null) {
            for (File f : viejos) {
                f.delete();
            }
        }
        Platform.runLater(() -> {
            raiz.getChildren().clear();
            grupos.clear();
            hojas.clear();
            procesos.clear();
        });
        int n = selectorNodos.getValue();
        boolean sinDespliegue = vacias.isSelected();

        avisar("1) Levantando " + n + " nodos...");
        for (int i = 1; i <= n; i++) {
            lanzarNodo(i, i > 1 ? "" + (5000 + i - 1) : null);
            dormir(1000);
        }
        dormir(1000);
        avisar("2) Levantando " + (n * 4) + " celulas servidor vacias...");
        for (int i = 1; i <= n; i++) {
            for (int k = 1; k <= 4; k++) {
                lanzarCelula("cel" + i + "-" + k, "" + (5000 + i));
            }
        }
        dormir(2000);
        avisar("3) Levantando " + n + " GUIs y el gestor...");
        for (int i = 1; i <= n; i++) {
            lanzarGui("gui" + i, "" + (5000 + i));
        }
        lanzarGestor("gestor1", "" + (5000 + n), !sinDespliegue);
        avisar("Listo: " + n + " nodos, " + (n * 4) + " celulas, " + n + " GUIs y el gestor."
                + (sinDespliegue ? " Las celulas estan vacias." : " El gestor despliega los genes en unos 5 s."));
        Platform.runLater(() -> {
            refrescarProcesos();
            TreeItem<String> primero = grupos.get("5001");
            if (primero != null) {
                arbol.getSelectionModel().select(primero);
            }
        });
    }

    private void detenerTodo() {
        int cuantos = 0;
        for (Proceso p : vivos()) {
            ProcessHandle.of(p.pid).ifPresent(h -> h.destroy());
            cuantos++;
        }
        avisar("Detuve " + cuantos + " procesos.");
    }

    private void agregarNodo() {
        int mayor = 0;
        for (Proceso p : procesos.values()) {
            if (p.tipo.equals("NODO")) {
                mayor = Math.max(mayor, Integer.parseInt(p.id.substring(4)));
            }
        }
        String contacto = puertoNodoVivo();
        if (contacto == null) {
            avisar("No hay ningun nodo vivo para usarlo de contacto.");
            return;
        }
        lanzarNodo(mayor + 1, contacto);
        avisar("Lance nodo" + (mayor + 1) + " con contacto en el puerto " + contacto
                + ". El resto de la malla la descubre solo.");
    }

    private void agregarCelula() {
        String puerto = puertoSeleccionado();
        if (puerto == null) {
            return;
        }
        String n = "" + (Integer.parseInt(puerto) - 5000);
        int k = 1;
        while (procesos.containsKey("cel" + n + "-" + k)) {
            k++;
        }
        lanzarCelula("cel" + n + "-" + k, puerto);
    }

    private void agregarGui() {
        String puerto = puertoSeleccionado();
        if (puerto == null) {
            return;
        }
        String id = "gui" + (Integer.parseInt(puerto) - 5000);
        if (procesos.containsKey(id) && procesos.get(id).vivo()) {
            char letra = 'b';
            while (procesos.containsKey(id + letra) && procesos.get(id + letra).vivo()) {
                letra++;
            }
            id = id + letra;
        }
        lanzarGui(id, puerto);
    }

    private void abrirGestor() {
        String puerto = puertoSeleccionado();
        if (puerto == null) {
            puerto = puertoNodoVivo();
        }
        if (puerto == null) {
            avisar("No hay ningun nodo vivo.");
            return;
        }
        int k = 1;
        while (procesos.containsKey("gestor" + k) && procesos.get("gestor" + k).vivo()) {
            k++;
        }
        lanzarGestor("gestor" + k, puerto, false);
    }

    private void terminarSeleccion() {
        Proceso p = procesoSeleccionado();
        if (p == null) {
            avisar("Selecciona un proceso (no un grupo).");
            return;
        }
        ProcessHandle.of(p.pid).ifPresent(h -> h.destroy());
        avisar("Termine " + p.id + " (como si se hubiera cerrado su consola).");
    }

    private void reiniciarSeleccion() {
        Proceso p = procesoSeleccionado();
        if (p == null) {
            avisar("Selecciona un proceso (no un grupo).");
            return;
        }
        if (p.vivo()) {
            avisar(p.id + " sigue vivo. Terminalo primero.");
            return;
        }
        List<String> comando = new ArrayList<>(p.comando);
        if (p.tipo.equals("NODO")) {
            // Su contacto original pudo haber muerto: entra por cualquier nodo vivo
            int i = comando.indexOf("nodo.NodoMain");
            while (comando.size() > i + 3) {
                comando.remove(comando.size() - 1);
            }
            String contacto = puertoNodoVivo();
            if (contacto != null) {
                comando.add(contacto);
            }
        }
        lanzar(p.id, p.tipo, p.puerto, comando);
    }

    // ================= Lista de procesos =================

    private List<Proceso> vivos() {
        List<Proceso> lista = new ArrayList<>();
        for (Proceso p : RegistroProcesos.leer()) {
            if (p.vivo()) {
                lista.add(p);
            }
        }
        return lista;
    }

    private String puertoNodoVivo() {
        for (Proceso p : procesos.values()) {
            if (p.tipo.equals("NODO") && p.vivo()) {
                return p.puerto;
            }
        }
        return null;
    }

    private Proceso procesoSeleccionado() {
        TreeItem<String> item = arbol.getSelectionModel().getSelectedItem();
        if (item == null) {
            return null;
        }
        return procesos.get(item.getValue());
    }

    private String puertoSeleccionado() {
        TreeItem<String> item = arbol.getSelectionModel().getSelectedItem();
        if (item == null) {
            avisar("Primero selecciona un nodo en la lista.");
            return null;
        }
        if (item.getValue().startsWith(GRUPO)) {
            return "" + (5000 + Integer.parseInt(item.getValue().substring(GRUPO.length())));
        }
        Proceso p = procesos.get(item.getValue());
        return p == null ? null : p.puerto;
    }

    private void refrescarProcesos() {
        for (Proceso p : RegistroProcesos.leer()) {
            procesos.put(p.id, p);
        }
        int vivosN = 0;
        int celulas = 0;
        int clones = 0;
        for (Proceso p : procesos.values()) {
            colocar(p);
            if (p.vivo()) {
                vivosN++;
                if (p.tipo.equals("CELULA") || p.tipo.equals("CLON")) {
                    celulas++;
                }
                if (p.tipo.equals("CLON")) {
                    clones++;
                }
            }
        }
        resumen.setText(vivosN + " procesos vivos\n" + celulas + " celulas servidor (" + clones + " clones)");
        arbol.refresh();
        // Si aparecio un proceso nuevo en el grupo que estoy viendo, lo agrego a la vista
        TreeItem<String> sel = arbol.getSelectionModel().getSelectedItem();
        if (sel != null && sel.getValue().startsWith(GRUPO) && consolas.size() != consolasDe(sel).size()) {
            mostrando = "";
            mostrarSeleccion();
        }
    }

    // Pone el proceso en el grupo de su nodo, ordenado: nodo, celulas, clones, GUIs, gestor
    private void colocar(Proceso p) {
        if (hojas.containsKey(p.id)) {
            return;
        }
        TreeItem<String> grupo = grupos.get(p.puerto);
        if (grupo == null) {
            grupo = new TreeItem<>(GRUPO + (Integer.parseInt(p.puerto) - 5000));
            grupo.setExpanded(true);
            grupos.put(p.puerto, grupo);
            int pos = 0;
            while (pos < raiz.getChildren().size()
                    && raiz.getChildren().get(pos).getValue().compareTo(grupo.getValue()) < 0) {
                pos++;
            }
            raiz.getChildren().add(pos, grupo);
        }
        TreeItem<String> hoja = new TreeItem<>(p.id);
        hojas.put(p.id, hoja);
        int pos = 0;
        while (pos < grupo.getChildren().size()
                && clave(procesos.get(grupo.getChildren().get(pos).getValue())).compareTo(clave(p)) < 0) {
            pos++;
        }
        grupo.getChildren().add(pos, hoja);
    }

    private String clave(Proceso p) {
        List<String> orden = List.of("NODO", "CELULA", "CLON", "GUI", "GESTOR");
        return orden.indexOf(p.tipo) + "-" + p.id;
    }

    // Celda del arbol: punto verde si esta vivo, gris si termino
    private class CeldaProceso extends TreeCell<String> {
        @Override
        protected void updateItem(String valor, boolean vacio) {
            super.updateItem(valor, vacio);
            if (vacio || valor == null) {
                setText(null);
                setStyle("");
                return;
            }
            if (valor.startsWith(GRUPO)) {
                setText(valor);
                setStyle("-fx-font-weight: bold;");
                return;
            }
            Proceso p = procesos.get(valor);
            boolean vivo = p != null && p.vivo();
            String extra = "";
            if (p != null && p.tipo.equals("CLON")) {
                extra = "  (clon de " + p.padre + ")";
            } else if (p != null && (p.tipo.equals("GUI") || p.tipo.equals("GESTOR"))) {
                extra = "  [ventana]";
            }
            setText((vivo ? "\u25CF " : "\u25CB ") + valor + extra + (vivo ? "" : "  - terminado"));
            setStyle("-fx-text-fill: " + (vivo ? "#2e7d32" : "#9e9e9e") + ";");
        }
    }

    // ================= Consolas =================

    private List<Proceso> consolasDe(TreeItem<String> grupo) {
        // En la vista de grupo van el nodo, sus celulas y sus clones (las ventanas casi no imprimen)
        List<Proceso> lista = new ArrayList<>();
        for (TreeItem<String> h : grupo.getChildren()) {
            Proceso p = procesos.get(h.getValue());
            if (p != null && !p.tipo.equals("GUI") && !p.tipo.equals("GESTOR")) {
                lista.add(p);
            }
        }
        return lista;
    }

    private void mostrarSeleccion() {
        TreeItem<String> item = arbol.getSelectionModel().getSelectedItem();
        if (item == null || item.getValue().equals(mostrando)) {
            return;
        }
        mostrando = item.getValue();
        consolas.clear();

        if (item.getValue().startsWith(GRUPO)) {
            List<Proceso> lista = consolasDe(item);
            GridPane rejilla = new GridPane();
            rejilla.setHgap(6);
            rejilla.setVgap(6);
            int columnas = lista.size() <= 4 ? 2 : 3;
            for (int i = 0; i < lista.size(); i++) {
                Consola c = new Consola(lista.get(i));
                consolas.add(c);
                rejilla.add(c, i % columnas, i / columnas);
                GridPane.setHgrow(c, Priority.ALWAYS);
                GridPane.setVgrow(c, Priority.ALWAYS);
            }
            zonaConsolas.setCenter(rejilla);
        } else {
            Proceso p = procesos.get(item.getValue());
            if (p == null) {
                return;
            }
            Consola c = new Consola(p);
            consolas.add(c);
            zonaConsolas.setCenter(c);
        }
    }

    // Muestra el log de un proceso y va leyendo lo que se le agregue
    private static class Consola extends VBox {
        private File archivo;
        private long leido = 0;
        private TextArea area = new TextArea();

        Consola(Proceso p) {
            archivo = p.log();
            Label titulo = new Label(p.id + "   (" + p.tipo.toLowerCase() + ", PID " + p.pid + ")"
                    + (p.vivo() ? "" : "   TERMINADO"));
            titulo.setStyle("-fx-font-weight: bold;");
            area.setEditable(false);
            area.setWrapText(false);
            area.setStyle("-fx-font-family: 'Consolas', monospace; -fx-font-size: 11px;");
            getChildren().addAll(titulo, area);
            setSpacing(2);
            setMinSize(0, 0);
            area.setPrefSize(100, 100);
            VBox.setVgrow(area, Priority.ALWAYS);
            // Si el log es muy largo, empiezo por el final
            if (archivo.length() > 60000) {
                leido = archivo.length() - 60000;
            }
            leerNuevo();
        }

        void leerNuevo() {
            if (!archivo.isFile() || archivo.length() <= leido) {
                return;
            }
            try (RandomAccessFile f = new RandomAccessFile(archivo, "r")) {
                f.seek(leido);
                byte[] nuevo = new byte[(int) Math.min(f.length() - leido, 200000)];
                f.readFully(nuevo);
                leido = leido + nuevo.length;
                area.appendText(new String(nuevo, StandardCharsets.ISO_8859_1));
                if (area.getLength() > 120000) {
                    area.deleteText(0, area.getLength() - 80000);
                }
            } catch (Exception e) {
                // el archivo se esta escribiendo: lo leo en la siguiente vuelta
            }
        }
    }

    // ================= Utilidades =================

    private void avisar(String texto) {
        Platform.runLater(() -> estado.setText(texto));
    }

    private void enHilo(Runnable r) {
        Thread t = new Thread(r);
        t.setDaemon(true);
        t.start();
    }

    private void dormir(int ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
        }
    }
}
