package br.edu.domino.aplicacao;

import br.edu.domino.dominio.Fase;
import br.edu.domino.dominio.Jogador;
import br.edu.domino.dominio.Lado;
import br.edu.domino.dominio.Modo;
import br.edu.domino.dominio.Partida;
import br.edu.domino.dominio.Peca;
import br.edu.domino.dominio.Sala;
import java.util.List;

public record VisaoSala(
        String sala, Modo modo, int lugares, boolean solo, boolean comCava, int cavaRestante, boolean resenha,
        Fase fase, int rodada, int partida, int vez, Long tempoRestanteMs,
        List<Peca> mesa, int indiceAbertura, int esquerda, int direita, int[] pontos,
        int vencedor, String resultado, List<String> eventos, List<JogadorVisivel> jogadores,
        int meuAssento, List<JogadaPossivel> possibilidades, boolean podeComprar,
        Boolean revancheDisponivel, Boolean revancheConfirmada, Integer confirmadosRevanche,
        boolean podePassar, int passesRestantes, int gatosRestantes, boolean aguardandoDenuncia, String jogadaDenunciavel, Peca aberturaObrigatoria) {

    static VisaoSala paraJogador(Sala sala, String id, Partida regras, long agora) {
        List<JogadorVisivel> jogadores = sala.jogadores().stream()
                .map(jogador -> JogadorVisivel.paraJogador(jogador, id, agora, sala.suspenso(jogador)))
                .toList();
        Jogador eu = sala.porId(id);
        boolean minhaVez = eu != null && sala.fase() == Fase.JOGANDO && sala.vez() == eu.assento()
                && !sala.suspenso(eu) && !sala.aguardandoDenuncia();
        List<JogadaPossivel> possibilidades = minhaVez
                ? eu.mao().stream()
                        .map(peca -> new JogadaPossivel(peca.a(), peca.b(), regras.ladosPossiveis(sala, eu, peca)))
                        .filter(jogada -> !jogada.lados().isEmpty())
                        .toList()
                : List.of();
        boolean finalizada = sala.fase() == Fase.FINALIZADA;
        return new VisaoSala(
                sala.id(), sala.modo(), sala.modo().lugares(), sala.solo(), sala.comCava(), sala.cavaRestante(), sala.resenha(),
                sala.fase(), sala.rodada(), sala.partida(), sala.vez(), sala.tempoRestante(agora),
                sala.mesa(), sala.indiceAbertura(), sala.esquerda(), sala.direita(), sala.pontos(), sala.vencedor(),
                sala.resultado(), sala.eventos(), jogadores, eu == null ? -1 : eu.assento(),
                possibilidades, eu != null && regras.podeComprar(sala, eu),
                finalizada ? sala.revancheDisponivel() : null,
                finalizada ? sala.confirmouRevanche(id) : null,
                finalizada ? sala.confirmadosRevanche() : null,
                eu != null && regras.podePassar(sala, eu), sala.passesRestantes(eu), sala.gatosRestantes(eu),
                sala.aguardandoDenuncia(), sala.jogadaDenunciavel(eu),
                minhaVez ? regras.pecaObrigatoriaNaAbertura(sala) : null);
    }

    public record JogadorVisivel(String nome, int assento, boolean pronto, int quantidade,
            boolean bot, boolean conectado, List<Peca> mao, boolean suspenso) {
        private static JogadorVisivel paraJogador(Jogador jogador, String id, long agora, boolean suspenso) {
            return new JogadorVisivel(jogador.nome(), jogador.assento(), jogador.pronto(), jogador.quantidadeDePecas(),
                    jogador.bot(), jogador.conectado(agora), jogador.id().equals(id) ? jogador.mao() : null, suspenso);
        }
    }

    public record JogadaPossivel(int a, int b, List<Lado> lados) {
    }
}
