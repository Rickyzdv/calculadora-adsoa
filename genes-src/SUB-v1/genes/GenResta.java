package genes;

import comun.Gen;

// Gen de resta, version 1.
public class GenResta implements Gen {

    public String codigo() {
        return "SUB";
    }

    public String version() {
        return "v1";
    }

    public double ejecutar(double a, double b) {
        return a - b;
    }
}
