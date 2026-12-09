package br.edu.domino.dominio;

public enum Modo {
    DUPLAS(4), DUELO(2), TRIO(3);

    private final int lugares;

    Modo(int lugares) {
        this.lugares = lugares;
    }
    public int lugares() {
        return lugares;
    }

    int ladosNoPlacar() {
        return this == DUPLAS ? 2 : lugares;
    }

    int ladoNoPlacar(int assento) {
        return this == DUPLAS ? assento % 2 : assento;
    }
}
