package comun;

// Lo que debe cumplir todo microservicio ("gen") para que una celula lo pueda cargar.
//
// El programa base de la celula solo conoce esta interfaz. No sabe sumar ni
// dividir: esa logica vive en archivos .jar dentro de la carpeta genes/, y la
// celula los carga a memoria mientras esta corriendo.
public interface Gen {

    // Servicio que atiende: SUM, SUB, MUL, DIV... De aqui sale su Codigo de Contenido (SUM_REQ).
    String codigo();

    // Version del gen: v1, v2...
    String version();

    // La operacion en si
    double ejecutar(double a, double b);
}
