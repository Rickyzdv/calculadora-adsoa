package genes;

import comun.Gen;

// Gen de suma, version 1.
public class GenSuma implements Gen {

    public String codigo() {
        return "SUM";
    }

    public String version() {
        return "v1";
    }

    public double ejecutar(double a, double b) {
        return a + b;
    }
}
