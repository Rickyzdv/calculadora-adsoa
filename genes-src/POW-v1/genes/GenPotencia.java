package genes;

import comun.Gen;

// Gen de potencia (a elevado a la b), version 1.
//
// No existia en el segundo parcial. Sirve para demostrar que una celula puede
// adquirir una funcionalidad completamente nueva sin tocar su programa base:
// basta con dejar este archivo en genes/ y darlo de alta desde el gestor.
public class GenPotencia implements Gen {

    public String codigo() {
        return "POW";
    }

    public String version() {
        return "v1";
    }

    public double ejecutar(double a, double b) {
        return Math.pow(a, b);
    }
}
