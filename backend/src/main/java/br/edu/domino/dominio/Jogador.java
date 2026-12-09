package br.edu.domino.dominio;

import java.util.ArrayList;
import java.util.List;

public final class Jogador {
    String id, nome;
    int assento = -1;
    boolean pronto, bot, saiu;
    long ultimoSinal;
    List<Peca> mao = new ArrayList<>();
    Jogador() {
    }

    public Jogador(String id, String nome, boolean bot, long agora) {
        this.id = id;
        this.nome = nome;
        this.bot = bot;
        this.pronto = bot;
        this.ultimoSinal = agora;
    }

    public String id() { return id; }
    public String nome() { return nome; }
    public int assento() { return assento; }
    public boolean pronto() { return pronto; }
    public boolean bot() { return bot; }
    public boolean saiu() { return saiu; }
    public List<Peca> mao() { return List.copyOf(mao); }
    public int quantidadeDePecas() { return mao.size(); }

    public void confirmarPronto() {
        pronto = true;
    }

    public void registrarSinal(long agora) {
        ultimoSinal = agora;
    }

    public boolean ausenteDesde(long limite) {
        return !bot && ultimoSinal < limite;
    }

    public boolean conectado(long agora) {
        return bot || (!saiu && agora - ultimoSinal <= 5_000);
    }
}
