package genes;

import comun.Gen;

// Gen de multiplicacion, version 1.
public class GenMultiplicacion implements Gen {

    public String codigo() {
        return "MUL";
    }

    public String version() {
        return "v1";
    }

    public double ejecutar(double a, double b) {
        return a * b;
    }
}
