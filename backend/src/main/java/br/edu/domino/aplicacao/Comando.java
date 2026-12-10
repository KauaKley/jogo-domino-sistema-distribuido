package br.edu.domino.aplicacao;

import br.edu.domino.dominio.Lado;
import br.edu.domino.dominio.Modo;
import br.edu.domino.dominio.Peca;

public sealed interface Comando {
    String jogador();

    record Criar(String jogador, String nome, Modo modo, boolean comCava, boolean solo, boolean resenha) implements Comando {
        public Criar(String jogador, String nome, Modo modo, boolean comCava, boolean solo) {
            this(jogador, nome, modo, comCava, solo, false);
        }
    }

    sealed interface NaSala extends Comando {
        String sala();
    }

    record Entrar(String sala, String jogador, String nome) implements NaSala {
    }

    enum Acao {
        ESTADO, SAIR, PRONTO
    }

    record Simples(String sala, String jogador, Acao acao) implements NaSala {
    }

    record Revanche(String sala, String jogador, String partida) implements NaSala {
    }

    record Denunciar(String sala, String jogador, String jogada) implements NaSala {
    }

    sealed interface Operacao extends NaSala {
        String identificador();
    }

    record Passar(String sala, String jogador, String identificador) implements Operacao {
    }

    record Comprar(String sala, String jogador, String identificador) implements Operacao {
    }

    record Jogar(String sala, String jogador, String identificador, Peca peca, Lado lado) implements Operacao {
    }
}
