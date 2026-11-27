package gestor;

import java.util.ArrayList;
import java.util.List;

import comun.Topologia;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.collections.FXCollections;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.Separator;
import javafx.scene.control.Spinner;
import javafx.scene.control.TextArea;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;
import javafx.scene.shape.Line;
import javafx.scene.shape.Rectangle;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.scene.text.Text;
import javafx.stage.Stage;
import javafx.util.Duration;

// Ventana del Gestor de Servicios.
//
// Izquierda: la TOPOLOGIA dibujada (nodos en malla, y junto a cada nodo sus
//            celulas con los genes que tienen activos). Se redibuja cada segundo
//            con lo que dicen los latidos. Una celula se selecciona con un clic.
// Derecha:   alta, baja y modificacion de genes en la celula seleccionada, el
//            nivel requerido de cada servicio, pruebas de falla y la bitacora.
public class VentanaGestor extends Application {

    private static final double ANCHO = 780;
    private static final double ALTO = 650;

    private Pane lienzo = new Pane();
    private Label resumen = new Label("Escuchando latidos...");
    private Label etiquetaSeleccion = new Label("Ninguna (haz clic en una celula servidor)");
    private ComboBox<String> comboArchivo = new ComboBox<>();
    private ComboBox<String> comboActivo = new ComboBox<>();
    private ComboBox<String> comboServicio = new ComboBox<>();
    private Spinner<Integer> selectorNivel = new Spinner<>(0, 64, 4);
    private CheckBox ajustar = new CheckBox("Ajustar tambien el nivel requerido del servicio");
    private TextArea tablaServicios = new TextArea();
    private TextArea area = new TextArea();

    private String seleccionada = null;

    @Override
    public void start(Stage stage) {

        // ---------- TOPOLOGIA ----------
        lienzo.setPrefSize(ANCHO, ALTO);
        lienzo.setMinSize(ANCHO, ALTO);
        lienzo.setStyle("-fx-background-color: white; -fx-border-color: #c8c8c8;");
        resumen.setStyle("-fx-font-weight: bold;");
        VBox izquierda = new VBox(4, resumen, lienzo);
        izquierda.setPadding(new Insets(8, 4, 8, 10));

        // ---------- CELULA SELECCIONADA ----------
        etiquetaSeleccion.setWrapText(true);
        etiquetaSeleccion.setStyle("-fx-text-fill: #1565c0;");

        comboArchivo.setPrefWidth(150);
        Button botonAlta = new Button("Alta");
        Button botonModificar = new Button("Modificar");
        botonAlta.setOnAction(e -> {
            if (haySeleccion() && comboArchivo.getValue() != null) {
                GestorMain.alta(seleccionada, comboArchivo.getValue(), ajustar.isSelected());
            }
        });
        botonModificar.setOnAction(e -> {
            if (haySeleccion() && comboArchivo.getValue() != null) {
                GestorMain.modificar(seleccionada, comboArchivo.getValue());
            }
        });
        HBox filaAlta = new HBox(6, new Label("Gen en disco:"), comboArchivo, botonAlta, botonModificar);
        filaAlta.setAlignment(Pos.CENTER_LEFT);

        comboActivo.setPrefWidth(150);
        Button botonBaja = new Button("Baja");
        botonBaja.setOnAction(e -> {
            if (haySeleccion() && comboActivo.getValue() != null) {
                GestorMain.baja(seleccionada, comboActivo.getValue(), ajustar.isSelected());
            }
        });
        HBox filaBaja = new HBox(6, new Label("Gen activo:   "), comboActivo, botonBaja);
        filaBaja.setAlignment(Pos.CENTER_LEFT);
        ajustar.setSelected(true);

        // ---------- SERVICIOS Y NIVELES ----------
        String letra = "-fx-font-family: 'Consolas', monospace; -fx-font-size: 11px;";
        tablaServicios.setEditable(false);
        tablaServicios.setPrefRowCount(6);
        tablaServicios.setStyle(letra);
        comboServicio.setPrefWidth(90);
        selectorNivel.setPrefWidth(70);
        Button botonNivel = new Button("Fijar nivel");
        botonNivel.setOnAction(e -> {
            if (comboServicio.getValue() != null) {
                GestorMain.fijarNivel(comboServicio.getValue(), selectorNivel.getValue());
            }
        });
        HBox filaNivel = new HBox(6, new Label("Servicio:"), comboServicio, selectorNivel, botonNivel);
        filaNivel.setAlignment(Pos.CENTER_LEFT);

        // ---------- DESPLIEGUE Y PRUEBAS ----------
        Button botonDesplegar = new Button("Despliegue estandar (1 de cada servicio por nodo)");
        botonDesplegar.setOnAction(e -> {
            Thread t = new Thread(() -> GestorMain.desplegar());
            t.setDaemon(true);
            t.start();
        });
        Button botonSilenciar = new Button("Silenciar");
        Button botonReanudar = new Button("Reanudar");
        Button botonMatar = new Button("Terminar celula");
        botonSilenciar.setOnAction(e -> {
            if (haySeleccion()) {
                GestorMain.control(seleccionada, "SILENCIAR");
            }
        });
        botonReanudar.setOnAction(e -> {
            if (haySeleccion()) {
                GestorMain.control(seleccionada, "REANUDAR");
            }
        });
        botonMatar.setOnAction(e -> {
            if (haySeleccion()) {
                GestorMain.control(seleccionada, "MATAR");
            }
        });
        HBox filaPruebas = new HBox(6, botonSilenciar, botonReanudar, botonMatar);

        // ---------- BITACORA ----------
        area.setEditable(false);
        area.setWrapText(true);
        area.setStyle(letra);

        VBox derecha = new VBox(7,
                titulo("Celula seleccionada"), etiquetaSeleccion, filaAlta, filaBaja, ajustar,
                new Separator(),
                titulo("Servicios: celulas activas y nivel requerido"), tablaServicios, filaNivel,
                new Separator(),
                titulo("Despliegue"), botonDesplegar,
                titulo("Pruebas de falla (sobre la celula seleccionada)"), filaPruebas,
                new Separator(),
                titulo("Bitacora del gestor"), area);
        derecha.setPadding(new Insets(8, 10, 8, 6));
        derecha.setPrefWidth(430);
        VBox.setVgrow(area, Priority.ALWAYS);
        HBox.setHgrow(derecha, Priority.ALWAYS);

        HBox raiz = new HBox(izquierda, derecha);
        raiz.setStyle("-fx-background-color: #f5f5f5;");

        stage.setTitle("Gestor de Servicios ADSOA - " + GestorMain.miId + " (nodo en " + GestorMain.contacto + ")");
        stage.setScene(new Scene(raiz, 1230, 700));
        stage.setOnCloseRequest(e -> System.exit(0));
        stage.show();

        ponerOpciones(comboArchivo, GestorMain.genesEnDisco());
        comboArchivo.setOnShowing(e -> ponerOpciones(comboArchivo, GestorMain.genesEnDisco()));

        try {
            GestorMain.conectar(this);
        } catch (Exception e) {
            mostrarLinea("No se pudo conectar al nodo en " + GestorMain.contacto);
        }

        // Cada segundo: reviso quien dejo de latir y redibujo todo
        Timeline reloj = new Timeline(new KeyFrame(Duration.seconds(1), e -> refrescar()));
        reloj.setCycleCount(Timeline.INDEFINITE);
        reloj.play();
    }

    private Label titulo(String texto) {
        Label l = new Label(texto);
        l.setStyle("-fx-font-weight: bold;");
        return l;
    }

    private boolean haySeleccion() {
        if (seleccionada == null) {
            mostrarLinea("Primero selecciona una celula servidor en la topologia.");
            return false;
        }
        return true;
    }

    public void mostrarLinea(String texto) {
        Platform.runLater(() -> area.appendText(texto + "\n"));
    }

    // Cambia las opciones de un combo solo si son distintas (para no perder lo elegido)
    private void ponerOpciones(ComboBox<String> combo, List<String> opciones) {
        if (!combo.getItems().equals(opciones)) {
            String elegido = combo.getValue();
            combo.setItems(FXCollections.observableArrayList(opciones));
            if (opciones.contains(elegido)) {
                combo.setValue(elegido);
            } else if (!opciones.isEmpty()) {
                combo.setValue(opciones.get(0));
            }
        }
    }

    // ---------------- Refresco ----------------

    private void refrescar() {
        Topologia topo = GestorMain.topo;
        topo.limpiar();
        for (String novedad : topo.tomarNovedades()) {
            area.appendText("   [topologia] " + novedad + "\n");
        }

        List<Topologia.Nodo> nodos = topo.nodos();
        List<Topologia.Celula> celulas = topo.celulas();
        int servidores = 0;
        for (Topologia.Celula c : celulas) {
            if (c.tipo.equals("SERVER")) {
                servidores++;
            }
        }
        resumen.setText("Topologia del Campo de Datos: " + nodos.size() + " nodos, " + celulas.size()
                + " celulas (" + servidores + " servidor)");

        // Tabla de servicios
        String t = String.format("%-9s %-8s %-6s %s%n", "Servicio", "Activas", "Nivel", "Estado");
        for (String servicio : topo.servicios()) {
            int activas = topo.conGen(servicio).size();
            int nivel = topo.nivel(servicio);
            String estado = activas >= nivel ? "OK" : "DEFICIT: faltan " + (nivel - activas);
            t = t + String.format("%-9s %-8d %-6d %s%n", servicio, activas, nivel, estado);
        }
        tablaServicios.setText(t);
        ponerOpciones(comboServicio, topo.servicios());

        // Celula seleccionada
        Topologia.Celula sel = seleccionada == null ? null : topo.celula(seleccionada);
        if (seleccionada != null && sel == null) {
            etiquetaSeleccion.setText(seleccionada + " ya no esta en la topologia");
            ponerOpciones(comboActivo, new ArrayList<>());
        } else if (sel != null) {
            etiquetaSeleccion.setText(sel.id + "  en " + sel.nodo + "  [" + sel.estado + "]  genes: "
                    + sel.genesTexto());
            ponerOpciones(comboActivo, new ArrayList<>(sel.genes.keySet()));
        }

        dibujar(nodos, topo);
    }

    // ---------------- Dibujo de la topologia ----------------

    private void dibujar(List<Topologia.Nodo> nodos, Topologia topo) {
        lienzo.getChildren().clear();
        double cx = ANCHO / 2;
        double cy = ALTO / 2 - 10;
        int n = nodos.size();
        double radio = n <= 1 ? 0 : 115;

        double[] x = new double[n];
        double[] y = new double[n];
        double[] angulo = new double[n];
        for (int i = 0; i < n; i++) {
            // Empieza arriba a la izquierda y avanza en el sentido del reloj
            angulo[i] = Math.toRadians(-135 + i * 360.0 / n);
            x[i] = cx + radio * Math.cos(angulo[i]);
            y[i] = cy + radio * Math.sin(angulo[i]);
        }

        // Enlaces de la malla (segun los vecinos que anuncia cada nodo)
        for (int i = 0; i < n; i++) {
            for (int j = i + 1; j < n; j++) {
                if (nodos.get(i).vecinos.contains(nodos.get(j).id)
                        || nodos.get(j).vecinos.contains(nodos.get(i).id)) {
                    Line enlace = new Line(x[i], y[i], x[j], y[j]);
                    enlace.setStroke(Color.web("#607d8b"));
                    enlace.setStrokeWidth(2.5);
                    lienzo.getChildren().add(enlace);
                }
            }
        }

        double anchoCaja = 122;
        double altoCaja = 40;
        double hueco = 6;

        for (int i = 0; i < n; i++) {
            List<Topologia.Celula> suyas = topo.deNodo(nodos.get(i).id);
            // Bloque de celulas: 2 columnas, colocado hacia afuera de la malla
            int filas = (suyas.size() + 1) / 2;
            double anchoBloque = 2 * anchoCaja + hueco;
            double altoBloque = filas * (altoCaja + hueco);
            double bx = x[i] + 178 * Math.cos(angulo[i]) - anchoBloque / 2;
            double by = y[i] + 178 * Math.sin(angulo[i]) - altoBloque / 2;
            bx = Math.max(4, Math.min(ANCHO - anchoBloque - 4, bx));
            by = Math.max(4, Math.min(ALTO - altoBloque - 30, by));

            for (int k = 0; k < suyas.size(); k++) {
                Topologia.Celula c = suyas.get(k);
                double px = bx + (k % 2) * (anchoCaja + hueco);
                double py = by + (k / 2) * (altoCaja + hueco);

                Line union = new Line(x[i], y[i], px + anchoCaja / 2, py + altoCaja / 2);
                union.setStroke(Color.web("#cfd8dc"));
                lienzo.getChildren().add(0, union); // al fondo

                Rectangle caja = new Rectangle(px, py, anchoCaja, altoCaja);
                caja.setArcWidth(10);
                caja.setArcHeight(10);
                caja.setFill(Color.web(colorDe(c)));
                caja.setStroke(Color.web("#78909c"));
                if (c.id.startsWith("clon-")) {
                    caja.getStrokeDashArray().addAll(5.0, 4.0); // los clones, con borde punteado
                }
                if (c.id.equals(seleccionada)) {
                    caja.setStroke(Color.web("#ff9500"));
                    caja.setStrokeWidth(3);
                }

                Text nombre = new Text(px + 7, py + 16, c.id);
                nombre.setFont(Font.font("System", FontWeight.BOLD, 12));
                String abajo = c.tipo.equals("SERVER") ? c.genesTexto() : "celula " + c.tipo;
                if (c.estado.equals("SILENCIADA")) {
                    abajo = abajo + " (muda)";
                }
                Text genes = new Text(px + 7, py + 32, abajo);
                genes.setFont(Font.font("System", 11));

                lienzo.getChildren().addAll(caja, nombre, genes);
                if (c.tipo.equals("SERVER")) {
                    caja.setOnMouseClicked(e -> seleccionar(c.id));
                    nombre.setOnMouseClicked(e -> seleccionar(c.id));
                    genes.setOnMouseClicked(e -> seleccionar(c.id));
                }
            }
        }

        // Los nodos van al final para quedar encima de las lineas
        for (int i = 0; i < n; i++) {
            Circle circulo = new Circle(x[i], y[i], 31);
            circulo.setFill(Color.web("#37474f"));
            Text nombre = new Text(x[i] - 20, y[i] - 1, nodos.get(i).id);
            nombre.setFill(Color.WHITE);
            nombre.setFont(Font.font("System", FontWeight.BOLD, 12));
            Text cuantas = new Text(x[i] - 20, y[i] + 13, nodos.get(i).celulas + " cel.");
            cuantas.setFill(Color.web("#cfd8dc"));
            cuantas.setFont(Font.font("System", 10));
            lienzo.getChildren().addAll(circulo, nombre, cuantas);
        }

        // Leyenda
        String[][] leyenda = { { "#c8e6c9", "con genes" }, { "#eeeeee", "vacia" }, { "#ffe0b2", "silenciada" },
                { "#cfe2ff", "GUI" }, { "#e2d5f5", "gestor" } };
        double lx = 10;
        for (String[] l : leyenda) {
            Rectangle r = new Rectangle(lx, ALTO - 22, 14, 14);
            r.setFill(Color.web(l[0]));
            r.setStroke(Color.web("#78909c"));
            Text txt = new Text(lx + 19, ALTO - 10, l[1]);
            txt.setFont(Font.font("System", 11));
            lienzo.getChildren().addAll(r, txt);
            lx = lx + 30 + l[1].length() * 6.5;
        }
        Text nota = new Text(lx + 10, ALTO - 10, "borde punteado = clon");
        nota.setFont(Font.font("System", 11));
        lienzo.getChildren().add(nota);
    }

    private String colorDe(Topologia.Celula c) {
        if (c.tipo.equals("GUI")) {
            return "#cfe2ff";
        } else if (c.tipo.equals("GESTOR")) {
            return "#e2d5f5";
        } else if (c.estado.equals("SILENCIADA")) {
            return "#ffe0b2";
        } else if (c.genes.isEmpty()) {
            return "#eeeeee";
        }
        return "#c8e6c9";
    }

    private void seleccionar(String id) {
        seleccionada = id;
        refrescar();
    }
}
