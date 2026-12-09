package br.edu.domino.dominio;

import br.edu.domino.aplicacao.Comando;
import br.edu.domino.aplicacao.Estado;
import br.edu.domino.aplicacao.Motor;

import com.google.gson.Gson;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ModosTest {
    private long agora = 10_000;
    private final Motor motor = new Motor(() -> agora);

    private Sala iniciar(Modo modo, boolean cava) {
        return iniciar(modo, cava, false);
    }

    private Sala iniciar(Modo modo, boolean cava, boolean solo) {
        Motor.Resultado criada = motor.executar(new Comando.Criar("p0", "Pessoa 1", modo, cava, solo));
        assertTrue(criada.ok(), criada.mensagem());
        String codigo = criada.estado().sala();
        if (!solo) {
            for (int i = 1; i < modo.lugares(); i++)
                assertTrue(motor.executar(new Comando.Entrar(codigo, "p" + i, "Pessoa " + (i + 1))).ok());
            assertFalse(motor.executar(new Comando.Entrar(codigo, "extra", "Extra")).ok());
            for (int i = 0; i < modo.lugares(); i++)
                assertTrue(motor.executar(new Comando.Simples(codigo, "p" + i, Comando.Acao.PRONTO)).ok());
        }
        Sala sala = motor.estadoParaReplicacao(0).sala(codigo);
        assertEquals(Fase.JOGANDO, sala.fase);
        return sala;
    }

    @Test
    void distribuicaoEmDueloETrio() {
        for (Modo modo : List.of(Modo.DUELO, Modo.TRIO)) {
            for (boolean cava : List.of(false, true)) {
                Sala sala = iniciar(modo, cava);
                int mao = cava ? 7 : modo == Modo.DUELO ? 14 : 9;
                assertTrue(sala.jogadores.stream().allMatch(jogador -> jogador.mao.size() == mao));
                assertEquals(cava ? 28 - mao * modo.lugares() : 0, sala.cava.size());
                assertEquals(modo.lugares(), sala.pontos.length);
            }
        }
    }

    @Test
    void cavaPermiteUmaCompraPorTurnoERepetirPedidoNaoCompraOutraPeca() {
        for (Modo modo : List.of(Modo.DUELO, Modo.TRIO)) {
            Sala sala = iniciar(modo, true);
            Jogador vez = sala.porAssento(sala.vez);
            Jogador outro = sala.porAssento((sala.vez + 1) % modo.lugares());
            sala.mesa.add(new Peca(1, 1));
            sala.esquerda = sala.direita = 1;
            vez.mao = new ArrayList<>(List.of(new Peca(2, 3)));
            outro.mao = new ArrayList<>(List.of(new Peca(3, 5)));
            sala.cava = new ArrayList<>(List.of(new Peca(2, 4), new Peca(0, 1), new Peca(4, 5)));

            assertFalse(motor.executar(new Comando.Comprar(sala.id, outro.id, "fora-da-vez")).ok());
            assertTrue(motor.executar(new Comando.Comprar(sala.id, vez.id, "compra1")).ok());
            assertTrue(motor.executar(new Comando.Comprar(sala.id, vez.id, "compra1")).ok());
            assertFalse(motor.executar(new Comando.Comprar(sala.id, vez.id, "compra2")).ok());
            assertEquals(2, sala.cava.size());
            assertTrue(vez.mao.contains(new Peca(4, 5)));
            assertEquals(outro.assento, sala.vez);

            assertTrue(motor.executar(new Comando.Comprar(sala.id, outro.id, "encaixou")).ok());
            assertFalse(motor.executar(new Comando.Comprar(sala.id, outro.id, "mais-uma")).ok());
            assertEquals(1, sala.cava.size());
            assertEquals(outro.assento, sala.vez);
            assertTrue(motor.executar(new Comando.Jogar(sala.id, outro.id, "jogar-compra",
                    new Peca(0, 1), Lado.DIREITA)).ok());
        }
    }

    @Test
    void maquinasContinuamJogandoAposRestaurarReplica() {
        Sala sala = iniciar(Modo.DUPLAS, false, true);
        assertEquals(3, sala.jogadores.stream().filter(jogador -> jogador.bot).count());
        assertTrue(sala.jogadores.stream().allMatch(jogador -> jogador.mao.size() == 7));
        Jogador pessoa = sala.porId("p0");
        assertTrue(sala.porAssento((pessoa.assento + 2) % 4).bot);
        if (sala.vez == pessoa.assento) {
            Jogador parceiro = sala.porAssento((pessoa.assento + 2) % 4);
            List<Peca> maoDoParceiro = parceiro.mao;
            parceiro.mao = pessoa.mao;
            pessoa.mao = maoDoParceiro;
            sala.vez = parceiro.assento;
        }

        Motor reserva = new Motor(() -> agora);
        Gson gson = new Gson();
        String instantaneo = gson.toJson(motor.estadoParaReplicacao(1));
        reserva.restaurarEstado(gson.fromJson(instantaneo, Estado.class));
        reserva.verificarAusencias();
        restaurarPrazoDaMaquina(reserva.estadoParaReplicacao(0).sala(sala.id));
        assertFalse(reserva.processarTurnosAutomaticos());
        agora += 4_999;
        assertFalse(reserva.processarTurnosAutomaticos());
        agora++;
        assertTrue(reserva.processarTurnosAutomaticos());
        Sala restaurada = reserva.estadoParaReplicacao(0).sala(sala.id);
        assertEquals(1, restaurada.mesa.size());
        assertEquals(Fase.JOGANDO, restaurada.fase);
    }

    @Test
    void dueloETrioSoloPreenchemLugaresComMaquinas() {
        for (Modo modo : List.of(Modo.DUELO, Modo.TRIO)) {
            Sala sala = iniciar(modo, false, true);
            assertEquals(modo.lugares() - 1, sala.jogadores.stream().filter(jogador -> jogador.bot).count());
            assertEquals(modo == Modo.DUELO ? 14 : 9, sala.porId("p0").mao.size());
            assertFalse(motor.executar(new Comando.Entrar(sala.id, "extra", "Extra")).ok());
        }
    }

    @Test
    void maquinaCompraQuandoNaoTemEncaixe() {
        Sala sala = iniciar(Modo.DUELO, true, true);
        Jogador bot = sala.jogadores.stream().filter(jogador -> jogador.bot).findFirst().orElseThrow();
        sala.vez = bot.assento;
        sala.mesa.add(new Peca(1, 1));
        sala.esquerda = sala.direita = 1;
        bot.mao = new ArrayList<>(List.of(new Peca(2, 3)));
        sala.cava = new ArrayList<>(List.of(new Peca(0, 1)));
        restaurarPrazoDaMaquina(sala);
        agora += 5_000;
        assertTrue(motor.processarTurnosAutomaticos());
        assertTrue(sala.cava.isEmpty());
        assertEquals(2, sala.mesa.size());
    }

    @Test
    void turnoAutomaticoCompraUmaVezEPassaQuandoNaoEncaixa() {
        for (boolean maquina : List.of(false, true)) {
            Sala sala = iniciar(Modo.DUELO, true, maquina);
            Jogador comprador = sala.jogadores.stream()
                    .filter(jogador -> jogador.bot == maquina).findFirst().orElseThrow();
            Jogador outro = sala.porAssento(1 - comprador.assento);
            sala.vez = comprador.assento;
            sala.prazoTurno = agora;
            sala.mesa.add(new Peca(1, 1));
            sala.esquerda = sala.direita = 1;
            comprador.mao = new ArrayList<>(List.of(new Peca(2, 3)));
            sala.cava = new ArrayList<>(List.of(new Peca(0, 1), new Peca(4, 5)));

            assertTrue(motor.processarTurnosAutomaticos());
            assertEquals(List.of(new Peca(0, 1)), sala.cava);
            assertTrue(comprador.mao.contains(new Peca(4, 5)));
            assertEquals(1, sala.mesa.size());
            assertEquals(outro.assento, sala.vez);
        }
    }

    private void restaurarPrazoDaMaquina(Sala sala) {
        sala.prazoTurno = agora + 5_000;
    }

    @Test
    void jogadorOnlineTemDoisMinutosEExpiracaoJogaPecaValida() {
        Sala sala = iniciar(Modo.DUELO, false);
        Jogador jogador = sala.porAssento(sala.vez);
        Jogador rival = sala.porAssento(1 - sala.vez);
        sala.mesa.add(new Peca(3, 3));
        sala.esquerda = sala.direita = 3;
        jogador.mao = new ArrayList<>(List.of(new Peca(3, 4), new Peca(1, 2)));
        rival.mao = new ArrayList<>(List.of(new Peca(2, 4), new Peca(5, 6)));
        assertEquals(agora + 120_000, sala.prazoTurno);

        agora += 119_999;
        assertFalse(motor.processarTurnosAutomaticos());
        assertEquals(1, sala.mesa.size());

        agora++;
        Motor.Resultado resposta = motor.executar(new Comando.Jogar(sala.id, jogador.id, "tarde", new Peca(3, 4), Lado.DIREITA));
        assertTrue(resposta.ok());
        assertTrue(resposta.mensagem().contains("Tempo esgotado"));
        assertEquals(2, sala.mesa.size());
        assertEquals("[3|3]", sala.mesa.get(sala.indiceAbertura).toString());
        assertEquals("[1|2]", jogador.mao.get(0).toString());
        assertEquals(rival.assento, sala.vez);
        assertEquals(agora + 120_000, sala.prazoTurno);
        assertFalse(motor.processarTurnosAutomaticos());
    }

    @Test
    void pausaPreservaTempoRestanteAposReconexao() {
        Sala sala = iniciar(Modo.TRIO, false);
        long prazo = sala.prazoTurno;
        agora += 5_001;
        assertTrue(motor.verificarAusencias());
        assertEquals(Fase.PAUSADA, sala.fase);
        agora += 10_000;
        for (Jogador jogador : sala.jogadores)
            motor.executar(new Comando.Simples(sala.id, jogador.id, Comando.Acao.ESTADO));
        assertTrue(motor.verificarAusencias());
        assertEquals(Fase.JOGANDO, sala.fase);
        assertEquals(prazo + 10_000, sala.prazoTurno);
    }

    @Test
    void soloTemRelogioParaPessoaERevancheImediataComMesmaMaquina() {
        Sala sala = iniciar(Modo.DUELO, false, true);
        Jogador pessoa = sala.porId("p0");
        Jogador bot = sala.porAssento(1 - pessoa.assento);
        Jogador primeiro = sala.porAssento(sala.vez);
        assertEquals(agora + (primeiro.bot ? 5_000 : 120_000), sala.prazoTurno);
        if (primeiro.bot) {
            bot.mao = new ArrayList<>(List.of(new Peca(1, 1), new Peca(2, 3)));
            pessoa.mao = new ArrayList<>(List.of(new Peca(1, 6)));
            agora += 5_000;
            assertTrue(motor.processarTurnosAutomaticos());
        }
        assertEquals(pessoa.assento, sala.vez);
        assertEquals(agora + 120_000, sala.prazoTurno);

        finalizarDuelo(sala, pessoa);
        assertTrue(motor.executar(new Comando.Revanche(sala.id, pessoa.id, "1")).ok());
        assertEquals(Fase.JOGANDO, sala.fase);
        assertEquals(2, sala.partida);
        assertSame(bot, sala.porId(bot.id));
        assertEquals(14, pessoa.mao.size());
    }

    @Test
    void revancheOnlineAguardaTodosEPreservaOsAssentos() {
        Sala sala = iniciar(Modo.DUELO, true);
        Jogador pessoa = sala.porId("p0");
        Jogador rival = sala.porId("p1");
        int assento = pessoa.assento;
        finalizarDuelo(sala, pessoa);

        assertTrue(motor.executar(new Comando.Revanche(sala.id, pessoa.id, "1")).ok());
        assertTrue(motor.executar(new Comando.Revanche(sala.id, pessoa.id, "1")).ok());
        assertEquals(Fase.FINALIZADA, sala.fase);
        assertEquals(1, sala.confirmacoesRevanche.size());
        assertTrue(motor.executar(new Comando.Revanche(sala.id, rival.id, "1")).ok());

        assertEquals(Fase.JOGANDO, sala.fase);
        assertEquals(2, sala.partida);
        assertEquals(1, sala.rodada);
        assertEquals(-1, sala.vencedor);
        assertEquals(assento, pessoa.assento);
        assertSame(rival, sala.porAssento(1 - assento));
        assertArrayEquals(new int[] { 0, 0 }, sala.pontos);
        assertTrue(sala.mesa.isEmpty());
        assertEquals(14, sala.cava.size());
        assertFalse(motor.executar(new Comando.Revanche(sala.id, pessoa.id, "1")).ok());
    }

    @Test
    void saidaDeJogadorImpedeRevancheComOMesmoGrupo() {
        Sala sala = iniciar(Modo.DUELO, false);
        Jogador pessoa = sala.porId("p0");
        finalizarDuelo(sala, pessoa);
        assertTrue(motor.executar(new Comando.Simples(sala.id, "p1", Comando.Acao.SAIR)).ok());
        assertFalse(motor.executar(new Comando.Revanche(sala.id, pessoa.id, "1")).ok());
    }

    private void finalizarDuelo(Sala sala, Jogador vencedor) {
        sala.mesa.clear();
        bater(sala, vencedor, "batida", new Peca(6, 6),
                new Peca(6, 1), new Peca(1, 2), new Peca(2, 6));
        assertEquals(Fase.FINALIZADA, sala.fase);
    }

    @Test
    void tresBatidasComunsDaoTresPontosEVitoriaEmTodosOsFormatos() {
        for (Modo modo : Modo.values()) {
            for (boolean solo : List.of(false, true)) {
                for (boolean cava : List.of(false, true)) {
                    if (cava && modo == Modo.DUPLAS) continue;
                    Sala sala = iniciar(modo, cava, solo);
                    Jogador abridor = sala.porAssento(sala.vez);
                    assertTrue(abridor.mao.stream().anyMatch(peca -> peca.bucha() && peca.contem(1)));
                    assertFalse(sala.cava.stream().anyMatch(peca -> peca.bucha() && peca.contem(1)));

                    Jogador pessoa = sala.porId("p0");
                    int lado = modo.ladoNoPlacar(pessoa.assento);
                    for (int rodada = 1; rodada <= 3; rodada++) {
                        bater(sala, pessoa, "rodada" + rodada, new Peca(1, 3), new Peca(1, 1));
                        assertEquals(rodada, sala.pontos[lado]);
                        if (rodada < 3) {
                            assertEquals(Fase.JOGANDO, sala.fase);
                            assertEquals(rodada + 1, sala.rodada);
                            assertEquals(pessoa.assento, sala.vez);
                            assertTrue(sala.mesa.isEmpty());
                        }
                    }
                    assertEquals(Fase.FINALIZADA, sala.fase);
                    assertEquals(3, sala.rodada);
                    assertEquals(lado, sala.vencedor);
                }
            }
        }
    }

    @Test
    void segueAposTresRodadasComDoisAUmAteUmLadoAtingirTresPontos() {
        for (Modo modo : Modo.values()) {
            for (boolean solo : List.of(false, true)) {
                for (boolean cava : List.of(false, true)) {
                    if (cava && modo == Modo.DUPLAS) continue;
                    Sala sala = iniciar(modo, cava, solo);
                    Jogador pessoa = sala.porId("p0");
                    int ladoPessoa = modo.ladoNoPlacar(pessoa.assento);
                    Jogador rival = sala.porAssento((pessoa.assento + 1) % modo.lugares());
                    int ladoRival = modo.ladoNoPlacar(rival.assento);

                    bater(sala, pessoa, "primeira", new Peca(1, 3), new Peca(1, 1));
                    bater(sala, rival, "segunda", new Peca(1, 3), new Peca(1, 1));
                    bater(sala, pessoa, "terceira", new Peca(1, 3), new Peca(1, 1));
                    assertEquals(4, sala.rodada);
                    assertEquals(Fase.JOGANDO, sala.fase);
                    assertEquals(-1, sala.vencedor);
                    int[] pontos = new int[sala.pontos.length];
                    pontos[ladoPessoa] = 2;
                    pontos[ladoRival] = 1;
                    assertArrayEquals(pontos, sala.pontos);

                    bater(sala, rival, "quarta", new Peca(1, 3), new Peca(1, 1));
                    assertEquals(5, sala.rodada);
                    assertEquals(Fase.JOGANDO, sala.fase);
                    assertEquals(2, sala.pontos[ladoRival]);

                    bater(sala, rival, "quinta", new Peca(1, 3), new Peca(1, 1));
                    assertEquals(5, sala.rodada);
                    assertEquals(Fase.FINALIZADA, sala.fase);
                    assertEquals(3, sala.pontos[ladoRival]);
                    assertEquals(ladoRival, sala.vencedor);
                }
            }
        }
    }

    @Test
    void buchadaELasquineValemDoisEPodemDecidirAPartidaNaSegundaRodada() {
        for (Modo modo : Modo.values()) {
            for (boolean solo : List.of(false, true)) {
                for (boolean cava : List.of(false, true)) {
                    if (cava && modo == Modo.DUPLAS) continue;
                    Sala sala = iniciar(modo, cava, solo);
                    Jogador pessoa = sala.porId("p0");
                    int lado = modo.ladoNoPlacar(pessoa.assento);
                    bater(sala, pessoa, "buchada", new Peca(4, 4), new Peca(2, 4));
                    assertEquals(2, sala.pontos[lado]);
                    assertEquals(Fase.JOGANDO, sala.fase);
                    assertEquals(2, sala.rodada);

                    bater(sala, pessoa, "lasquine", new Peca(1, 3), new Peca(1, 2), new Peca(2, 3));
                    assertEquals(4, sala.pontos[lado]);
                    assertEquals(Fase.FINALIZADA, sala.fase);
                    assertEquals(2, sala.rodada);
                    assertEquals(lado, sala.vencedor);
                    assertTrue(sala.resultado.startsWith("LASQUINÊ"));
                }
            }
        }
    }

    @Test
    void presoEncerraAPartidaNaPrimeiraRodadaEmTodosOsFormatos() {
        for (Modo modo : Modo.values()) {
            for (boolean solo : List.of(false, true)) {
                for (boolean cava : List.of(false, true)) {
                    if (cava && modo == Modo.DUPLAS) continue;
                    Sala sala = iniciar(modo, cava, solo);
                    Jogador pessoa = sala.porId("p0");
                    bater(sala, pessoa, "preso", new Peca(6, 6),
                            new Peca(6, 1), new Peca(1, 2), new Peca(2, 6));
                    int lado = modo.ladoNoPlacar(pessoa.assento);
                    assertEquals(3, sala.pontos[lado]);
                    assertEquals(Fase.FINALIZADA, sala.fase);
                    assertEquals(1, sala.rodada);
                    assertEquals(lado, sala.vencedor);
                    assertTrue(sala.resultado.startsWith("PRESO"));
                }
            }
        }
    }

    @Test
    void jogoFechadoDaTresPontosEEncerraAPartidaEmTodosOsFormatos() {
        for (Modo modo : Modo.values()) {
            for (boolean solo : List.of(false, true)) {
                for (boolean cava : List.of(false, true)) {
                    if (cava && modo == Modo.DUPLAS) continue;
                    Sala sala = iniciar(modo, cava, solo);
                    sala.cava.clear();
                    sala.vez = 0;
                    sala.mesa.add(new Peca(0, 0));
                    sala.esquerda = sala.direita = 0;
                    Jogador fechador = sala.porId("p0");
                    sala.porAssento(0).assento = fechador.assento;
                    fechador.assento = 0;
                    fechador.mao = new ArrayList<>(List.of(new Peca(0, 6), new Peca(4, 5)));
                    sala.porAssento(1).mao = new ArrayList<>(List.of(new Peca(1, 1)));
                    for (int assento = 2; assento < modo.lugares(); assento++)
                        sala.porAssento(assento).mao = new ArrayList<>(List.of(new Peca(assento, 5)));

                    assertTrue(motor.executar(new Comando.Jogar(sala.id, fechador.id,
                            "fechada", new Peca(0, 6), Lado.DIREITA)).ok());
                    int lado = modo.ladoNoPlacar(1);
                    assertEquals(3, sala.pontos[lado]);
                    assertEquals(Fase.FINALIZADA, sala.fase);
                    assertEquals(1, sala.rodada);
                    assertEquals(lado, sala.vencedor);
                    assertTrue(sala.resultado.startsWith("JOGO FECHADO"));
                }
            }
        }
    }

    private void bater(Sala sala, Jogador jogador, String operacao, Peca ultima, Peca... mesa) {
        sala.vez = jogador.assento;
        sala.mesa.addAll(List.of(mesa));
        sala.esquerda = mesa[0].a();
        sala.direita = mesa[mesa.length - 1].b();
        jogador.mao = new ArrayList<>(List.of(ultima));
        if (jogador.bot) {
            sala.prazoTurno = agora;
            assertTrue(motor.processarTurnosAutomaticos());
        } else {
            assertTrue(motor.executar(new Comando.Jogar(sala.id, jogador.id, operacao, ultima, Lado.DIREITA)).ok());
        }
    }

    @Test
    void trioFechaComEmpateNaMenorSomaEAbreOutraRodada() {
        Sala sala = iniciar(Modo.TRIO, false);
        sala.rodada = 3;
        sala.vez = 0;
        sala.mesa.add(new Peca(0, 0));
        sala.esquerda = sala.direita = 0;
        sala.porAssento(0).mao = new ArrayList<>(List.of(new Peca(0, 6), new Peca(2, 5)));
        sala.porAssento(1).mao = new ArrayList<>(List.of(new Peca(2, 3)));
        sala.porAssento(2).mao = new ArrayList<>(List.of(new Peca(1, 4)));
        String jogador = sala.porAssento(0).id;
        assertTrue(motor.executar(new Comando.Jogar(sala.id, jogador, "fecha", new Peca(0, 6), Lado.DIREITA)).ok());
        assertEquals(Fase.JOGANDO, sala.fase);
        assertEquals(4, sala.rodada);
        assertArrayEquals(new int[] { 0, 0, 0 }, sala.pontos);
        assertEquals(-1, sala.vencedor);
    }
}
