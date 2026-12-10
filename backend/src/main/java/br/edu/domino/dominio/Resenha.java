package br.edu.domino.dominio;

import java.util.Comparator;
import java.util.HashMap;
import java.util.Map;

final class Resenha {
    private static final int LIMITE_PASSES = 2;
    private static final int LIMITE_GATOS = 2;

    private final Map<Integer, Integer> gatos = new HashMap<>();
    private final Map<Integer, Integer> passes = new HashMap<>();
    private final Map<Integer, Integer> suspensoes = new HashMap<>();
    Peca buchaDeAbertura;
    UltimaJogada ultimaJogada;
    Revisao revisao;

    record UltimaJogada(String id, int assento, Peca peca, Lado lado, int esquerda, int direita, boolean gato) {
    }

    record Revisao(int assento, int pontos, String motivo) {
        boolean mesaFechada() {
            return motivo == null;
        }
    }

    void novaRodada(int rodada) {
        passes.clear();
        gatos.clear();
        suspensoes.values().removeIf(suspensao -> suspensao < rodada);
        buchaDeAbertura = null;
        ultimaJogada = null;
        revisao = null;
    }

    void definirAbertura(Jogador abridor) {
        buchaDeAbertura = abridor.mao.stream()
                .filter(Peca::bucha)
                .max(Comparator.comparingInt(Peca::a))
                .orElse(null);
    }

    int passesRestantes(Jogador jogador) {
        return LIMITE_PASSES - passes.getOrDefault(jogador.assento, 0);
    }

    int gatosRestantes(Jogador jogador) {
        return LIMITE_GATOS - gatos.getOrDefault(jogador.assento, 0);
    }

    void registrarGato(Jogador jogador) {
        gatos.merge(jogador.assento, 1, Integer::sum);
    }

    void registrarPasse(Jogador jogador) {
        passes.merge(jogador.assento, 1, Integer::sum);
    }

    void suspender(Jogador jogador, int rodada) {
        suspensoes.put(jogador.assento, rodada);
    }

    boolean suspenso(Jogador jogador, int rodada) {
        return suspensoes.getOrDefault(jogador.assento, -1) == rodada;
    }
}
