package br.edu.domino.dominio;

import br.edu.domino.aplicacao.Comando;
import br.edu.domino.aplicacao.Motor;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ResenhaTest {
    private long agora = 1_000;
    private final Motor motor = new Motor(() -> agora);

    private Sala iniciar(Modo modo) {
        var criada = motor.executar(new Comando.Criar("p0", "Pessoa 0", modo, false, false, true));
        assertTrue(criada.ok());
        String codigo = criada.estado().sala();
        for (int i = 1; i < modo.lugares(); i++)
            assertTrue(motor.executar(new Comando.Entrar(codigo, "p" + i, "Pessoa " + i)).ok());
        for (int i = 0; i < modo.lugares(); i++)
            assertTrue(motor.executar(new Comando.Simples(codigo, "p" + i, Comando.Acao.PRONTO)).ok());
        return motor.estadoParaReplicacao(0).sala(codigo);
    }

    @Test
    void resenhaSoPodeSerOnline() {
        var resultado = motor.executar(new Comando.Criar("p0", "Pessoa", Modo.DUELO, false, true, true));
        assertFalse(resultado.ok());
    }

    @Test
    void permiteDoisPassesMesmoComEncaixeEmTodosOsFormatos() {
        for (Modo modo : Modo.values()) {
            Sala sala = iniciar(modo);
            Jogador jogador = sala.porAssento(sala.vez);
            sala.mesa.add(new Peca(1, 1));
            sala.esquerda = sala.direita = 1;
            jogador.mao = new ArrayList<>(List.of(new Peca(1, 3), new Peca(2, 3)));
            int assento = jogador.assento;
            for (int passe = 1; passe <= 2; passe++) {
                sala.vez = assento;
                assertTrue(motor.executar(new Comando.Passar(sala.id, jogador.id, "passe" + passe)).ok());
                assertEquals((assento + 1) % modo.lugares(), sala.vez);
                // Entre os passes, outro jogador coloca uma peça válida.
                Jogador proximo = sala.porAssento(sala.vez);
                proximo.mao = new ArrayList<>(List.of(new Peca(1, 2), new Peca(4, 6)));
                assertTrue(motor.executar(new Comando.Jogar(sala.id, proximo.id, "j" + passe,
                        new Peca(1, 2), Lado.ESQUERDA)).ok());
                sala.esquerda = 1;
            }
            sala.vez = assento;
            assertFalse(motor.executar(new Comando.Passar(sala.id, jogador.id, "terceiro")).ok());
        }
    }

    @Test
    void gatoDenunciadoVoltaParaAMaoEAutorParticipaDaRodadaSeguinte() {
        Sala sala = iniciar(Modo.TRIO);
        Jogador autor = sala.porAssento(0);
        Jogador denunciante = sala.porAssento(1);
        prepararGato(sala, autor);
        assertTrue(motor.executar(new Comando.Jogar(sala.id, autor.id, "gato", new Peca(4, 5), Lado.ESQUERDA)).ok());
        String jogada = sala.jogadaDenunciavel(denunciante);
        assertNotNull(jogada);
        assertFalse(motor.executar(new Comando.Denunciar(sala.id, autor.id, jogada)).ok());
        // Passar não encerra a janela da jogada mais recente.
        assertTrue(motor.executar(new Comando.Passar(sala.id, denunciante.id, "passe")).ok());
        assertTrue(motor.executar(new Comando.Denunciar(sala.id, denunciante.id, jogada)).ok());
        assertEquals(List.of(new Peca(1, 1)), sala.mesa);
        assertEquals(0, sala.indiceAbertura);
        assertEquals(1, sala.esquerda);
        assertTrue(autor.mao.contains(new Peca(4, 5)));
        assertEquals(1, sala.gatosRestantes(autor));

        Jogador terceiro = sala.porAssento(2);
        terceiro.mao = new ArrayList<>(List.of(new Peca(1, 4)));
        assertTrue(motor.executar(new Comando.Jogar(sala.id, terceiro.id, "bateu", new Peca(1, 4), Lado.DIREITA)).ok());
        agora = sala.prazoTurno;
        assertTrue(motor.processarTurnosAutomaticos());
        assertEquals(2, sala.rodada);
        assertEquals(9, autor.mao.size());
        assertEquals(2, sala.gatosRestantes(autor));
        Peca abertura = terceiro.mao.stream().filter(Peca::bucha)
                .max(Comparator.comparingInt(Peca::a)).orElse(terceiro.mao.get(0));
        assertTrue(motor.executar(new Comando.Jogar(sala.id, terceiro.id, "nova-abertura",
                abertura, Lado.DIREITA)).ok());
        assertEquals(autor.assento, sala.vez);
        assertTrue(motor.executar(new Comando.Passar(sala.id, autor.id, "novo-passe")).ok());
    }

    @Test
    void denunciaExpiraQuandoUmaNovaPecaEJogada() {
        Sala sala = iniciar(Modo.DUELO);
        Jogador autor = sala.porAssento(0);
        Jogador denunciante = sala.porAssento(1);
        prepararGato(sala, autor);
        assertTrue(motor.executar(new Comando.Jogar(sala.id, autor.id, "gato", new Peca(4, 5), Lado.DIREITA)).ok());
        String gato = sala.jogadaDenunciavel(denunciante);
        denunciante.mao = new ArrayList<>(List.of(new Peca(5, 6), new Peca(0, 6)));
        assertTrue(motor.executar(new Comando.Jogar(sala.id, denunciante.id, "valida", new Peca(5, 6), Lado.DIREITA)).ok());
        assertFalse(motor.executar(new Comando.Denunciar(sala.id, denunciante.id, gato)).ok());
        String valida = sala.jogadaDenunciavel(autor);
        var resposta = motor.executar(new Comando.Denunciar(sala.id, autor.id, valida));
        assertTrue(resposta.ok());
        assertTrue(resposta.mensagem().contains("Nenhuma punição"));
        assertEquals(3, sala.mesa.size());
    }

    @Test
    void batidaComGatoTemJanelaDeDenunciaAntesDePontuar() {
        Sala sala = iniciar(Modo.DUELO);
        Jogador autor = sala.porAssento(0);
        Jogador denunciante = sala.porAssento(1);
        prepararGato(sala, autor);
        autor.mao = new ArrayList<>(List.of(new Peca(4, 5)));
        sala.pontos[autor.assento] = 2;
        assertTrue(motor.executar(new Comando.Jogar(sala.id, autor.id, "gato-final", new Peca(4, 5), Lado.DIREITA)).ok());
        assertTrue(sala.aguardandoDenuncia());
        assertEquals(2, sala.pontos[autor.assento]);
        assertEquals(Fase.JOGANDO, sala.fase);
        String alvo = sala.jogadaDenunciavel(denunciante);
        assertTrue(motor.executar(new Comando.Denunciar(sala.id, denunciante.id, alvo)).ok());
        assertFalse(sala.aguardandoDenuncia());
        assertEquals(List.of(new Peca(4, 5)), autor.mao);
        assertEquals(denunciante.assento, sala.vez);
    }

    @Test
    void primeiraRodadaSempreAbreComBuchaDeSeis() {
        for (Modo modo : Modo.values()) {
            Sala sala = iniciar(modo);
            Jogador abridor = sala.porAssento(sala.vez);
            Peca buchaDeSeis = new Peca(6, 6);
            assertTrue(abridor.mao.contains(buchaDeSeis));
            Peca outra = abridor.mao.stream().filter(peca -> !peca.equals(buchaDeSeis)).findFirst().orElseThrow();
            assertFalse(motor.executar(new Comando.Jogar(sala.id, abridor.id, "abertura-errada", outra, Lado.DIREITA)).ok());
            assertTrue(sala.mesa.isEmpty());
            assertEquals(2, sala.gatosRestantes(abridor));
            assertTrue(motor.executar(new Comando.Jogar(sala.id, abridor.id, "abertura", buchaDeSeis, Lado.DIREITA)).ok());
        }
    }

    @Test
    void gatoUsaAOrientacaoEscolhidaNasDuasPontas() {
        for (Lado lado : Lado.values()) {
            Sala sala = iniciar(Modo.DUELO);
            Jogador autor = sala.porAssento(sala.vez);
            sala.mesa.add(new Peca(4, 4));
            sala.esquerda = sala.direita = 4;
            autor.mao = new ArrayList<>(List.of(new Peca(3, 5), new Peca(2, 2)));
            Peca orientada = lado == Lado.ESQUERDA ? new Peca(3, 5) : new Peca(5, 3);
            assertTrue(motor.executar(new Comando.Jogar(sala.id, autor.id, "orientacao", orientada, lado)).ok());
            int indice = lado == Lado.ESQUERDA ? 0 : sala.mesa.size() - 1;
            assertEquals(orientada, sala.mesa.get(indice));
            assertEquals(3, lado == Lado.ESQUERDA ? sala.esquerda : sala.direita);
            assertEquals(1, sala.gatosRestantes(autor));
        }
    }

    @Test
    void terceiroGatoERecusadoEJogadorSemAcaoPassaAutomaticamente() {
        Sala sala = iniciar(Modo.TRIO);
        Jogador autor = sala.porAssento(0);
        Jogador outro = sala.porAssento(2);
        prepararGato(sala, autor);
        autor.mao = new ArrayList<>(List.of(new Peca(4, 5), new Peca(2, 3), new Peca(0, 0)));
        assertTrue(motor.executar(new Comando.Jogar(sala.id, autor.id, "primeiro", new Peca(4, 5), Lado.DIREITA)).ok());
        sala.vez = autor.assento;
        assertTrue(motor.executar(new Comando.Jogar(sala.id, autor.id, "segundo", new Peca(2, 3), Lado.DIREITA)).ok());
        sala.vez = autor.assento;
        var terceiro = motor.executar(new Comando.Jogar(sala.id, autor.id, "terceiro", new Peca(0, 0), Lado.DIREITA));
        assertFalse(terceiro.ok());
        assertEquals(0, sala.gatosRestantes(autor));
        assertTrue(autor.mao.contains(new Peca(0, 0)));
        sala.resenha.registrarPasse(autor);
        sala.resenha.registrarPasse(autor);
        sala.vez = outro.assento;
        outro.mao = new ArrayList<>(List.of(new Peca(3, 6), new Peca(1, 2)));

        assertTrue(motor.executar(new Comando.Jogar(sala.id, outro.id, "normal", new Peca(3, 6), Lado.DIREITA)).ok());
        assertEquals(1, sala.vez);
        assertTrue(sala.eventos.stream().anyMatch(evento -> evento.contains(autor.nome + " passou automaticamente")));
    }

    @Test
    void mesaSoFechaQuandoTodosEsgotamPassesEGatosESeguemSemEncaixe() {
        Sala sala = iniciar(Modo.DUELO);
        Jogador primeiro = sala.porAssento(0);
        Jogador segundo = sala.porAssento(1);
        prepararGato(sala, primeiro);
        primeiro.mao = new ArrayList<>(List.of(new Peca(2, 3), new Peca(2, 4), new Peca(6, 6)));
        segundo.mao = new ArrayList<>(List.of(new Peca(4, 5), new Peca(3, 5), new Peca(0, 0)));

        for (int passe = 1; passe <= 2; passe++) {
            for (Jogador jogador : List.of(primeiro, segundo)) {
                assertTrue(motor.executar(new Comando.Passar(sala.id, jogador.id, "passe" + passe)).ok());
                assertFalse(sala.aguardandoDenuncia());
                assertEquals(Fase.JOGANDO, sala.fase);
                assertEquals(1, sala.rodada);
            }
        }

        List<Peca> gatos = List.of(new Peca(2, 3), new Peca(4, 5), new Peca(2, 4), new Peca(3, 5));
        for (int i = 0; i < gatos.size(); i++) {
            Jogador jogador = i % 2 == 0 ? primeiro : segundo;
            assertTrue(motor.executar(new Comando.Jogar(sala.id, jogador.id,
                    "gato" + i, gatos.get(i), Lado.DIREITA)).ok());
            assertEquals(i == gatos.size() - 1, sala.aguardandoDenuncia());
        }

        assertEquals(0, sala.gatosRestantes(primeiro));
        assertEquals(0, sala.gatosRestantes(segundo));
        agora = sala.prazoTurno;
        assertTrue(motor.processarTurnosAutomaticos());
        assertEquals(Fase.FINALIZADA, sala.fase);
        assertEquals(3, sala.pontos[segundo.assento]);
        assertTrue(sala.resultado.startsWith("JOGO FECHADO"));
    }

    @Test
    void vencedorAbreAProximaRodadaComAMaiorBuchaDaNovaMao() {
        for (Modo modo : Modo.values()) {
            Sala sala = iniciar(modo);
            Jogador vencedor = sala.porAssento(sala.vez);
            sala.mesa.add(new Peca(6, 6));
            sala.esquerda = sala.direita = 6;
            vencedor.mao = new ArrayList<>(List.of(new Peca(3, 6)));
            assertTrue(motor.executar(new Comando.Jogar(sala.id, vencedor.id, "batida",
                    new Peca(3, 6), Lado.DIREITA)).ok());
            agora = sala.prazoTurno;
            assertTrue(motor.processarTurnosAutomaticos());
            assertEquals(2, sala.rodada);
            assertEquals(vencedor.assento, sala.vez);

            Peca esperada = vencedor.mao.stream().filter(Peca::bucha)
                    .max(Comparator.comparingInt(Peca::a)).orElse(null);
            var visao = motor.executar(new Comando.Simples(sala.id, vencedor.id, Comando.Acao.ESTADO)).estado();
            assertEquals(esperada, visao.aberturaObrigatoria());
            assertEquals(esperada == null ? vencedor.mao.size() : 1, visao.possibilidades().size());
        }
    }

    @Test
    void segundoAbridorEscolheQuinaSeNaoTemSenaESemBuchaPodeAbrirLivremente() {
        Sala sala = iniciar(Modo.DUELO);
        Jogador abridor = sala.porAssento(sala.vez);
        sala.rodada = 2;
        Peca quina = new Peca(5, 5);
        Peca quadra = new Peca(4, 4);
        Peca comum = new Peca(1, 6);
        abridor.mao = new ArrayList<>(List.of(quadra, comum, quina));
        sala.resenha.definirAbertura(abridor);
        assertFalse(motor.executar(new Comando.Jogar(sala.id, abridor.id, "quadra", quadra, Lado.DIREITA)).ok());
        assertFalse(motor.executar(new Comando.Jogar(sala.id, abridor.id, "comum", comum, Lado.DIREITA)).ok());
        assertFalse(motor.executar(new Comando.Passar(sala.id, abridor.id, "passe")).ok());
        agora = sala.prazoTurno;
        assertTrue(motor.processarTurnosAutomaticos());
        assertEquals(List.of(quina), sala.mesa);

        sala.mesa.clear();
        sala.vez = abridor.assento;
        abridor.mao = new ArrayList<>(List.of(comum, new Peca(2, 3)));
        sala.resenha.definirAbertura(abridor);
        assertTrue(motor.executar(new Comando.Jogar(sala.id, abridor.id, "abertura-livre", comum, Lado.DIREITA)).ok());
        assertEquals(List.of(comum), sala.mesa);
    }

    private void prepararGato(Sala sala, Jogador autor) {
        sala.vez = autor.assento;
        sala.mesa.add(new Peca(1, 1));
        sala.esquerda = sala.direita = 1;
        autor.mao = new ArrayList<>(List.of(new Peca(4, 5), new Peca(2, 3)));
    }
}
