package cliente;

import comun.Protocolo;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.beans.property.SimpleStringProperty;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.Spinner;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextArea;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;

// Ventana de la celula GUI, en JavaFX.
//
// Izquierda: la calculadora de siempre.
// Derecha:   los EVENTOS de esta GUI (una fila por folio), el detalle del evento
//            seleccionado (folio, huella, ACK) y la bitacora.
// Aqui solo aparece lo que esta GUI pidio. Lo de otras GUI se ignora y
// unicamente se cuenta ("mensajes ajenos ignorados").
public class VentanaGUI extends Application {

    private Label pantalla = new Label("0");
    private Label etiquetaEstado = new Label(" ");
    private Label etiquetaServidor = new Label(" ");
    private TextArea area = new TextArea();
    private TextArea detalle = new TextArea();
    private TableView<Evento> tabla = new TableView<>();
    private Label etiquetaAjenos = new Label("Mensajes ajenos ignorados: 0");

    private String primerNumero = "";
    private String segundoNumero = "";
    private String operador = "";

    private static final String NARANJA = "#ff9500";
    private static final String GRIS_NUMERO = "#fafafa";
    private static final String GRIS_ACCION = "#d2d2d2";

    // Simbolos con escapes unicode para evitar problemas de codificacion: x y division
    private static final String POR = "\u00D7";
    private static final String ENTRE = "\u00F7";

    @Override
    public void start(Stage stage) {

        // ---------- PANTALLA ----------
        pantalla.setStyle("-fx-font-size: 34px; -fx-font-weight: bold;");
        etiquetaEstado.setStyle("-fx-font-size: 12px; -fx-text-fill: #828282;");
        etiquetaServidor.setStyle("-fx-font-size: 11px; -fx-text-fill: #2e7d32;");

        VBox panelPantalla = new VBox(2, etiquetaEstado, pantalla, etiquetaServidor);
        panelPantalla.setAlignment(Pos.CENTER_RIGHT);
        panelPantalla.setPadding(new Insets(12, 16, 12, 16));
        panelPantalla.setStyle("-fx-background-color: white; -fx-border-color: #c8c8c8;");

        // ---------- BOTONES ----------
        GridPane panelBotones = new GridPane();
        panelBotones.setHgap(6);
        panelBotones.setVgap(6);
        panelBotones.setPadding(new Insets(8, 10, 8, 10));

        String[] etiquetas = {
                "C", "", "^", ENTRE,
                "7", "8", "9", POR,
                "4", "5", "6", "-",
                "1", "2", "3", "+",
                "0", ".", "", "="
        };

        for (int i = 0; i < etiquetas.length; i++) {
            if (etiquetas[i].equals("")) {
                continue; // hueco vacio
            }
            int columna = i % 4;
            int fila = i / 4;
            panelBotones.add(crearBoton(etiquetas[i]), columna, fila);
        }
        panelBotones.setAlignment(Pos.CENTER);

        // ---------- MINIMO DE ACK ----------
        Spinner<Integer> selectorMin = new Spinner<>(1, 64, ClienteMain.minAck);
        selectorMin.setPrefWidth(70);
        selectorMin.valueProperty().addListener((o, antes, ahora) -> ClienteMain.minAck = ahora);
        Label textoMin = new Label("Min. # de ACK:");
        HBox panelMin = new HBox(8, textoMin, selectorMin);
        panelMin.setAlignment(Pos.CENTER_LEFT);
        panelMin.setPadding(new Insets(4, 10, 10, 10));

        VBox izquierda = new VBox(panelPantalla, panelBotones, panelMin);
        izquierda.setMinWidth(350);
        izquierda.setMaxWidth(350);

        // ---------- TABLA DE EVENTOS ----------
        tabla.getColumns().add(columna("Folio", 120, 0));
        tabla.getColumns().add(columna("Operacion", 105, 1));
        tabla.getColumns().add(columna("ACK", 85, 2));
        tabla.getColumns().add(columna("Estado", 100, 3));
        tabla.getColumns().add(columna("Resultado", 95, 4));
        tabla.getColumns().add(columna("Atendio", 125, 5));
        tabla.setPlaceholder(new Label("Todavia no hay eventos de esta GUI"));
        tabla.setPrefHeight(135);
        tabla.setMinHeight(135);
        tabla.getSelectionModel().selectedItemProperty().addListener((o, antes, ahora) -> mostrarDetalle(ahora));

        // ---------- DETALLE Y BITACORA ----------
        String letra = "-fx-font-family: 'Consolas', monospace; -fx-font-size: 11px;";
        detalle.setEditable(false);
        detalle.setPrefRowCount(12);
        detalle.setMinHeight(175);
        detalle.setStyle(letra);
        detalle.setText("Selecciona un evento para ver su folio, huella y ACK.");
        area.setEditable(false);
        area.setWrapText(false);
        area.setStyle(letra);

        Label tituloEventos = new Label("Eventos de " + ClienteMain.miId + " (solo los que esta GUI solicito)");
        tituloEventos.setStyle("-fx-font-weight: bold;");
        Label tituloDetalle = new Label("Detalle del evento seleccionado");
        tituloDetalle.setStyle("-fx-font-weight: bold;");
        Label tituloBitacora = new Label("Bitacora");
        tituloBitacora.setStyle("-fx-font-weight: bold;");
        etiquetaAjenos.setStyle("-fx-font-size: 11px; -fx-text-fill: #828282;");

        VBox derecha = new VBox(4, tituloEventos, tabla, tituloDetalle, detalle, tituloBitacora, area, etiquetaAjenos);
        derecha.setPadding(new Insets(8, 10, 8, 4));
        VBox.setVgrow(area, Priority.ALWAYS);
        HBox.setHgrow(derecha, Priority.ALWAYS);

        // ---------- TODO JUNTO ----------
        HBox raiz = new HBox(izquierda, derecha);
        raiz.setStyle("-fx-background-color: #f5f5f5;");

        stage.setTitle("Calculadora ADSOA - " + ClienteMain.miId + " (nodo en " + ClienteMain.contacto + ")");
        stage.setScene(new Scene(raiz, 1010, 610));
        stage.setOnCloseRequest(e -> System.exit(0));
        stage.show();

        try {
            ClienteMain.conectar(this);
        } catch (Exception e) {
            mostrarLinea("No se pudo conectar al nodo en " + ClienteMain.contacto);
        }
    }

    // Una columna de la tabla. "cual" dice que dato del evento muestra.
    private TableColumn<Evento, String> columna(String titulo, int ancho, int cual) {
        TableColumn<Evento, String> c = new TableColumn<>(titulo);
        c.setPrefWidth(ancho);
        c.setSortable(false);
        c.setCellValueFactory(fila -> {
            Evento ev = fila.getValue();
            String texto;
            switch (cual) {
                case 0:
                    texto = ev.folio;
                    break;
                case 1:
                    texto = ev.operacion;
                    break;
                case 2:
                    texto = ev.acksTexto();
                    break;
                case 3:
                    texto = ev.estado;
                    break;
                case 4:
                    texto = ev.resultado;
                    break;
                default:
                    texto = ev.atendio;
            }
            return new SimpleStringProperty(texto);
        });
        return c;
    }

    private Button crearBoton(String etiqueta) {
        Button boton = new Button(etiqueta);
        boton.setPrefSize(76, 44);
        String color = GRIS_NUMERO;
        String texto = "black";
        if (esOperador(etiqueta) || etiqueta.equals("=")) {
            color = NARANJA;
            texto = "white";
        } else if (etiqueta.equals("C")) {
            color = GRIS_ACCION;
        }
        boton.setStyle("-fx-font-size: 20px; -fx-font-weight: bold; -fx-background-color: " + color
                + "; -fx-text-fill: " + texto + "; -fx-border-color: #d7d7d7;");
        boton.setOnAction(e -> presionar(etiqueta));
        return boton;
    }

    private boolean esOperador(String t) {
        return t.equals("+") || t.equals("-") || t.equals(POR) || t.equals(ENTRE) || t.equals("^");
    }

    // Boton de la calculadora -> servicio que se solicita
    private String servicioDe(String operador) {
        if (operador.equals("+")) {
            return "SUM";
        } else if (operador.equals("-")) {
            return "SUB";
        } else if (operador.equals(POR)) {
            return "MUL";
        } else if (operador.equals("^")) {
            return "POW";
        } else {
            return "DIV";
        }
    }

    private void presionar(String tecla) {

        if (tecla.equals("C")) {
            primerNumero = "";
            segundoNumero = "";
            operador = "";
            pantalla.setText("0");
            etiquetaEstado.setText(" ");
            etiquetaServidor.setText(" ");
            return;
        }

        if (esOperador(tecla)) {
            if (primerNumero.equals("")) {
                return;
            }
            operador = tecla;
            etiquetaEstado.setText(primerNumero + " " + operador);
            pantalla.setText("0");
            return;
        }

        if (tecla.equals("=")) {
            if (primerNumero.equals("") || operador.equals("") || segundoNumero.equals("")) {
                mostrarLinea("Falta completar la operacion.");
                return;
            }
            try {
                double a = Double.parseDouble(primerNumero);
                double b = Double.parseDouble(segundoNumero);
                etiquetaEstado.setText(primerNumero + " " + operador + " " + segundoNumero + " =");
                pantalla.setText("esperando...");
                etiquetaServidor.setText(" ");
                ClienteMain.enviarOperacion(a, servicioDe(operador), b);
            } catch (NumberFormatException ex) {
                mostrarLinea("Numero invalido.");
            }
            primerNumero = "";
            segundoNumero = "";
            operador = "";
            return;
        }

        if (operador.equals("")) {
            primerNumero = primerNumero + tecla;
            pantalla.setText(primerNumero);
        } else {
            segundoNumero = segundoNumero + tecla;
            pantalla.setText(segundoNumero);
        }
    }

    // ---------- Lo que ClienteMain llama desde el hilo de red ----------
    // Solo el hilo de la interfaz puede tocar la ventana: por eso Platform.runLater.

    public void mostrarResultado(String resultado, String servidor) {
        Platform.runLater(() -> {
            if (resultado.equals("rechazado") || resultado.equals("sin respuesta")) {
                // El evento no termino bien: abajo va el motivo
                pantalla.setText(resultado);
                etiquetaServidor.setText(servidor);
            } else if (resultado.startsWith("ERROR")) {
                // El texto completo del error no cabe en letra grande: va abajo, en chiquito
                pantalla.setText("Error");
                etiquetaServidor.setText(resultado + " (" + servidor + ")");
            } else {
                pantalla.setText(resultado);
                etiquetaServidor.setText("Atendido por " + servidor);
            }
        });
    }

    public void mostrarLinea(String texto) {
        Platform.runLater(() -> area.appendText(texto + "\n"));
    }

    public void mostrarAjenos(int cuantos) {
        Platform.runLater(() -> etiquetaAjenos.setText("Mensajes ajenos ignorados: " + cuantos
                + "  (eventos de otras GUI que pasaron por el Campo de Datos)"));
    }

    public void agregarEvento(Evento ev) {
        Platform.runLater(() -> {
            tabla.getItems().add(ev);
            tabla.getSelectionModel().select(ev);
            tabla.scrollTo(ev);
        });
    }

    public void actualizarEvento(Evento ev) {
        Platform.runLater(() -> {
            tabla.refresh();
            if (tabla.getSelectionModel().getSelectedItem() == ev) {
                mostrarDetalle(ev);
            }
        });
    }

    private void mostrarDetalle(Evento ev) {
        if (ev == null) {
            return;
        }
        String t = "";
        synchronized (ClienteMain.class) {
            t = t + "Folio:               " + ev.folio + "\n";
            t = t + "Codigo de Contenido: " + ev.servicio + "_REQ   (" + ev.operacion + ")\n";
            t = t + "Huella de origen:    " + Protocolo.instancia(ClienteMain.miId) + "\n";
            t = t + "Estado:              " + ev.estado + "\n";
            t = t + "ACK recibidos:       " + ev.acks.size() + " de " + ev.esperadas.size()
                    + " esperados, minimo " + ev.minAck + "\n";
            for (int i = 0; i < ev.acks.size(); i++) {
                t = t + "   " + ev.acks.get(i) + "   huella: " + ev.huellasAck.get(i) + "\n";
            }
            if (ev.ventanaCerrada && !ev.ausentes().isEmpty()) {
                t = t + "Ausentes:            " + String.join(", ", ev.ausentes()) + "\n";
            }
            if (!ev.atendio.equals("")) {
                t = t + "Respuesta:           " + ev.resultado + "  de " + ev.atendio + "\n";
                t = t + "Huella de respuesta: " + ev.huellaRespuesta + "\n";
                t = t + "Otras replicas:      " + ev.coinciden + " coinciden, " + ev.difieren + " difieren\n";
            }
        }
        detalle.setText(t);
    }
}
