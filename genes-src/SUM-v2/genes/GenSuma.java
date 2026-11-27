package genes;

import java.math.BigDecimal;

import comun.Gen;

// Gen de suma, version 2.
//
// La v1 suma con double, y eso arrastra errores de redondeo binario:
// 0.1 + 0.2 da 0.30000000000000004. Esta version suma con BigDecimal
// (aritmetica decimal exacta), asi que 0.1 + 0.2 da 0.3.
public class GenSuma implements Gen {

    public String codigo() {
        return "SUM";
    }

    public String version() {
        return "v2";
    }

    public double ejecutar(double a, double b) {
        BigDecimal suma = new BigDecimal(String.valueOf(a)).add(new BigDecimal(String.valueOf(b)));
        return suma.doubleValue();
    }
}
