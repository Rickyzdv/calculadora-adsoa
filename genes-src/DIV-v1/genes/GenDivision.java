package genes;

import comun.Gen;

// Gen de division, version 1.
public class GenDivision implements Gen {

    public String codigo() {
        return "DIV";
    }

    public String version() {
        return "v1";
    }

    public double ejecutar(double a, double b) {
        if (b == 0) {
            throw new ArithmeticException("division entre cero no se puede");
        }
        return a / b;
    }
}
