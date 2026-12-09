package br.edu.domino.dominio;

public record Peca(int a, int b) {
    boolean valida() {
        return a >= 0 && a <= 6 && b >= 0 && b <= 6;
    }

    boolean equivale(Peca outra) {
        return (a == outra.a && b == outra.b) || (a == outra.b && b == outra.a);
    }

    int outroValor(int valor) {
        return a == valor ? b : a;
    }

    int soma() {
        return a + b;
    }

    boolean bucha() {
        return a == b;
    }

    boolean contem(int valor) {
        return a == valor || b == valor;
    }

    @Override
    public String toString() {
        return "[" + a + "|" + b + "]";
    }
}
