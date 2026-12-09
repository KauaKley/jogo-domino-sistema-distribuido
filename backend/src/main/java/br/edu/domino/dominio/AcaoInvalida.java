package br.edu.domino.dominio;

public final class AcaoInvalida extends RuntimeException {
    public AcaoInvalida(String mensagem) {
        super(mensagem);
    }
}
