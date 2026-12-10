package br.edu.domino.dominio;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import java.util.function.LongSupplier;

public final class Partida {
    private static final int PONTOS_PARA_VENCER = 3;
    private static final long PRAZO_JOGADOR_MS = 120_000;
    private static final long ESPERA_MAQUINA_MS = 5_000;
    private static final long PRAZO_DENUNCIA_FINAL_MS = 8_000;

    private final LongSupplier relogio;
    private final Random sorteio = new Random();

    public Partida(LongSupplier relogio) {
        this.relogio = relogio;
    }

    public void jogar(Sala sala, Jogador jogador, Peca solicitada, Lado lado) {
        validarTurno(sala, jogador);

        if (!solicitada.valida())
            throw new AcaoInvalida("Peça inválida");
        Peca peca = jogador.mao.stream().filter(solicitada::equivale).findFirst()
                .orElseThrow(() -> new AcaoInvalida("Peça não pertence à mão"));
        int antigaEsq = sala.esquerda, antigaDir = sala.direita;
        boolean abertura = sala.mesa.isEmpty();
        if (!abertura && lado == null)
            throw new AcaoInvalida("Informe ESQUERDA ou DIREITA");
        Lado ponta = abertura ? Lado.DIREITA : lado;
        boolean encaixa = ladosComEncaixe(sala, peca).contains(ponta);
        if (!encaixa) {
            if (abertura)
                throw new AcaoInvalida("A primeira peça deve ser " + pecaObrigatoriaNaAbertura(sala));
            if (!sala.resenha())
                throw new AcaoInvalida(ponta == Lado.ESQUERDA
                        ? "Peça não encaixa na esquerda" : "Peça não encaixa na direita");
            if (sala.gatosRestantes(jogador) == 0)
                throw new AcaoInvalida("Você já usou os dois gatos desta rodada");
            sala.resenha.registrarGato(jogador);
        }
        if (abertura) {
            sala.mesa.add(peca);
            sala.esquerda = peca.a();
            sala.direita = peca.b();
        } else if (ponta == Lado.ESQUERDA) {
            Peca colocada = encaixa ? new Peca(peca.outroValor(sala.esquerda), sala.esquerda) : solicitada;
            sala.mesa.add(0, colocada);
            sala.indiceAbertura++;
            sala.esquerda = colocada.a();
        } else {
            Peca colocada = encaixa ? new Peca(sala.direita, peca.outroValor(sala.direita)) : solicitada;
            sala.mesa.add(colocada);
            sala.direita = colocada.b();
        }
        jogador.mao.remove(peca);
        sala.evento(jogador.nome + " jogou " + peca + " na " + (abertura ? "abertura" : ponta));
        if (sala.resenha()) {
            sala.resenha.ultimaJogada = new Resenha.UltimaJogada(UUID.randomUUID().toString(),
                    jogador.assento, peca, ponta, antigaEsq, antigaDir, !encaixa);
        }
        if (jogador.mao.isEmpty()) {
            String tipo;
            int pontos;
            if (peca.bucha() && antigaEsq == peca.a() && antigaDir == peca.a()) {
                tipo = "PRESO";
                pontos = 3;
            } else if (peca.bucha()) {
                tipo = "BUCHADA";
                pontos = 2;
            } else if (peca.equivale(new Peca(antigaEsq, antigaDir))) {
                tipo = "LASQUINÊ";
                pontos = 2;
            } else {
                tipo = "BATIDA COMUM";
                pontos = 1;
            }
            if (sala.resenha()) {
                avancar(sala, jogador.assento);
                abrirRevisao(sala, new Resenha.Revisao(jogador.assento, pontos, tipo));
            } else {
                concluirRodada(sala, jogador, pontos, tipo, jogador.assento);
            }
        } else {
            avancarEResolver(sala, jogador.assento);
        }
    }

    private void validarTurno(Sala sala, Jogador jogador) {
        if (sala.fase != Fase.JOGANDO)
            throw new AcaoInvalida("A partida está pausada ou não começou");
        if (sala.aguardandoDenuncia())
            throw new AcaoInvalida("Aguardando a janela de denúncia");
        if (jogador.assento != sala.vez || sala.suspenso(jogador))
            throw new AcaoInvalida("Não é a sua vez");
    }

    public boolean podePassar(Sala sala, Jogador jogador) {
        return sala.resenha() && sala.fase == Fase.JOGANDO && !sala.aguardandoDenuncia()
                && sala.vez == jogador.assento && !sala.suspenso(jogador) && sala.passesRestantes(jogador) > 0
                && (!aberturaObrigatoria(sala) || (sala.rodada == 1 && jogavel(sala, jogador)));
    }

    public void passar(Sala sala, Jogador jogador) {
        validarTurno(sala, jogador);
        if (!podePassar(sala, jogador))
            throw new AcaoInvalida("Passe voluntário indisponível");
        sala.resenha.registrarPasse(jogador);
        sala.evento(jogador.nome + " passou a vez");
        avancarEResolver(sala, jogador.assento);
    }

    private void avancarEResolver(Sala sala, int assento) {
        avancar(sala, assento);
        resolverTurnosSemAcao(sala);
    }

    private void resolverTurnosSemAcao(Sala sala) {
        if (!sala.resenha() || sala.aguardandoDenuncia())
            return;

        int ativos = jogadoresAtivos(sala).size();
        for (int verificados = 0; verificados < ativos; verificados++) {
            Jogador jogador = sala.porAssento(sala.vez);
            if (jogavel(sala, jogador) || podeFazerGato(sala, jogador)
                    || podeComprar(sala, jogador) || podePassar(sala, jogador))
                return;
            sala.evento(jogador.nome + " passou automaticamente por falta de jogada");
            if (ativos == 1) {
                concluirRodada(sala, null, 0, "Sem jogadas disponíveis", jogador.assento);
                return;
            }
            if (verificados == ativos - 1) {
                if (sala.resenha.ultimaJogada != null)
                    abrirRevisao(sala, new Resenha.Revisao(jogador.assento, 0, null));
                else
                    fechada(sala, jogador.assento);
                return;
            }
            avancar(sala, jogador.assento);
        }
    }

    private void abrirRevisao(Sala sala, Resenha.Revisao revisao) {
        sala.resenha.revisao = revisao;
        sala.prazoTurno = relogio.getAsLong() + PRAZO_DENUNCIA_FINAL_MS;
    }

    public String denunciar(Sala sala, Jogador jogador, String jogada) {
        if (!sala.podeDenunciar(jogador) || !sala.resenha.ultimaJogada.id().equals(jogada)
                || (sala.aguardandoDenuncia() && relogio.getAsLong() >= sala.prazoTurno))
            throw new AcaoInvalida("Essa jogada já não pode ser denunciada");
        Resenha.UltimaJogada ultima = sala.resenha.ultimaJogada;
        if (!ultima.gato())
            return "A peça encaixava. Nenhuma punição aplicada.";

        Jogador denunciado = sala.porAssento(ultima.assento());
        if (ultima.lado() == Lado.ESQUERDA) {
            sala.mesa.remove(0);
            sala.indiceAbertura--;
        } else {
            sala.mesa.remove(sala.mesa.size() - 1);
        }
        sala.esquerda = ultima.esquerda();
        sala.direita = ultima.direita();
        denunciado.mao.add(ultima.peca());
        sala.resenha.suspender(denunciado, sala.rodada + 1);
        sala.resenha.ultimaJogada = null;
        sala.resenha.revisao = null;
        marcarPrazo(sala);
        sala.evento(jogador.nome + " denunciou o gato de " + denunciado.nome
                + ". A peça voltou para a mão. " + denunciado.nome + " fica fora da próxima rodada.");
        resolverTurnosSemAcao(sala);
        return "Gato confirmado. O jogador fica fora da próxima rodada.";
    }

    private List<Jogador> jogadoresAtivos(Sala sala) {
        return sala.jogadores.stream().filter(jogador -> !sala.suspenso(jogador)).toList();
    }

    public void iniciarComNovosAssentos(Sala sala) {
        List<Integer> assentos = new ArrayList<>();
        for (int assento = 0; assento < sala.modo.lugares(); assento++)
            assentos.add(assento);
        Collections.shuffle(assentos, sorteio);
        for (int indice = 0; indice < assentos.size(); indice++)
            sala.jogadores.get(indice).assento = assentos.get(indice);
        iniciar(sala);
    }

    public void iniciar(Sala sala) {
        sala.pontos = new int[sala.modo.ladosNoPlacar()];
        sala.rodada = 0;
        if (sala.resenha()) sala.resenha = new Resenha();
        sala.vencedor = -1;
        sala.resultado = "";
        sala.inicioPausa = 0;
        sala.eventos.clear();
        sala.fase = Fase.JOGANDO;
        novaRodada(sala, -1, false);
    }

    private void novaRodada(Sala sala, int abridor, boolean houveVencedor) {
        sala.rodada++;
        List<Jogador> ativos = jogadoresAtivos(sala);
        if (ativos.isEmpty()) {
            sala.evento("Rodada " + sala.rodada + " pulada. Todos os jogadores estavam suspensos.");
            sala.rodada++;
            ativos = jogadoresAtivos(sala);
        }
        if (sala.resenha()) sala.resenha.novaRodada(sala.rodada);
        sala.mesa.clear();
        sala.indiceAbertura = 0;
        sala.esquerda = -1;
        sala.direita = -1;
        List<Peca> baralho = new ArrayList<>();
        for (int ladoEsquerdoPeca = 0; ladoEsquerdoPeca <= 6; ladoEsquerdoPeca++)
            for (int ladoDireitoPeca = ladoEsquerdoPeca; ladoDireitoPeca <= 6; ladoDireitoPeca++)
                baralho.add(new Peca(ladoEsquerdoPeca, ladoDireitoPeca));
        int lugares = sala.modo.lugares();
        int porJogador = sala.comCava ? 7 : baralho.size() / lugares;
        ativos = ativos.stream().sorted(Comparator.comparingInt(jogador -> jogador.assento)).toList();
        int totalDistribuido = ativos.size() * porJogador;
        do {
            Collections.shuffle(baralho, sorteio);
        } while (!distribuicaoValida(baralho, ativos.size(), totalDistribuido, sala.rodada == 1, sala.resenha()));
        for (Jogador jogador : sala.jogadores)
            jogador.mao.clear();
        for (int indice = 0; indice < totalDistribuido; indice++)
            ativos.get(indice % ativos.size()).mao.add(baralho.get(indice));
        sala.cava.clear();
        if (sala.comCava)
            sala.cava.addAll(baralho.subList(totalDistribuido, baralho.size()));

        if (abridor >= 0) {
            sala.vez = sala.suspenso(sala.porAssento(abridor)) ? proximoAtivo(sala, abridor) : abridor;
        } else {
            sala.vez = sala.jogadores.stream().filter(jogador -> jogador.mao.contains(pecaDeAbertura(sala.resenha())))
                    .findFirst().orElseThrow().assento;
        }
        if (sala.resenha() && houveVencedor)
            sala.resenha.definirAbertura(sala.porAssento(sala.vez));
        marcarPrazo(sala);
        sala.evento("Rodada " + sala.rodada + " iniciada. " + sala.porAssento(sala.vez).nome + " começa");
    }

    private Peca pecaDeAbertura(boolean resenha) {
        int valor = resenha ? 6 : 1;
        return new Peca(valor, valor);
    }

    private boolean aberturaObrigatoria(Sala sala) {
        return sala.mesa.isEmpty() && pecaObrigatoriaNaAbertura(sala) != null;
    }

    public Peca pecaObrigatoriaNaAbertura(Sala sala) {
        if (!sala.mesa.isEmpty())
            return null;
        if (sala.rodada == 1)
            return pecaDeAbertura(sala.resenha());
        return sala.resenha() ? sala.resenha.buchaDeAbertura : null;
    }

    private boolean distribuicaoValida(List<Peca> baralho, int lugares, int total, boolean primeiraRodada, boolean resenha) {
        int[] buchas = new int[lugares];
        boolean temAbertura = !primeiraRodada;
        for (int indice = 0; indice < total; indice++) {
            Peca peca = baralho.get(indice);
            if (!resenha && peca.bucha() && ++buchas[indice % lugares] == 5)
                return false;
            temAbertura |= peca.equals(pecaDeAbertura(resenha));
        }
        return temAbertura;
    }

    private boolean podeFazerGato(Sala sala, Jogador jogador) {
        return !sala.mesa.isEmpty() && sala.gatosRestantes(jogador) > 0 && !jogador.mao.isEmpty();
    }

    public List<Lado> ladosPossiveis(Sala sala, Jogador jogador, Peca peca) {
        if (podeFazerGato(sala, jogador))
            return List.of(Lado.ESQUERDA, Lado.DIREITA);
        return ladosComEncaixe(sala, peca);
    }

    private List<Lado> ladosComEncaixe(Sala sala, Peca peca) {
        if (sala.mesa.isEmpty()) {
            Peca obrigatoria = pecaObrigatoriaNaAbertura(sala);
            boolean aberturaValida = obrigatoria == null || peca.equals(obrigatoria);
            return aberturaValida ? List.of(Lado.DIREITA) : List.of();
        }
        List<Lado> lados = new ArrayList<>(2);
        if (peca.contem(sala.esquerda))
            lados.add(Lado.ESQUERDA);
        if (peca.contem(sala.direita))
            lados.add(Lado.DIREITA);
        return lados;
    }

    private boolean jogavel(Sala sala, Jogador jogador) {
        return jogador.mao.stream().anyMatch(peca -> !ladosComEncaixe(sala, peca).isEmpty());
    }

    public boolean podeComprar(Sala sala, Jogador jogador) {
        return sala.fase == Fase.JOGANDO && sala.vez == jogador.assento
                && !sala.aguardandoDenuncia() && !sala.suspenso(jogador)
                && !(sala.resenha() && aberturaObrigatoria(sala)) && sala.comCava && !sala.cava.isEmpty() && !jogavel(sala, jogador);
    }

    public boolean comprar(Sala sala, Jogador jogador) {
        if (!podeComprar(sala, jogador))
            throw new AcaoInvalida("Você só pode comprar na sua vez e sem peça que encaixe");
        Peca comprada = sala.cava.remove(sala.cava.size() - 1);
        jogador.mao.add(comprada);
        sala.evento(jogador.nome + " comprou uma peça");
        if (!ladosComEncaixe(sala, comprada).isEmpty())
            return true;
        sala.evento(jogador.nome + " comprou sem encaixe e passou a vez");
        avancarEResolver(sala, jogador.assento);
        return false;
    }

    private int proximoAtivo(Sala sala, int assento) {
        do {
            assento = (assento + 1) % sala.modo.lugares();
        } while (sala.suspenso(sala.porAssento(assento)));
        return assento;
    }

    private void avancar(Sala sala, int assento) {
        if (sala.resenha()) {
            sala.vez = proximoAtivo(sala, assento);
            marcarPrazo(sala);
            return;
        }
        if (sala.cava.isEmpty() && sala.jogadores.stream().noneMatch(jogador -> jogavel(sala, jogador))) {
            fechada(sala, assento);
            return;
        }
        do {
            sala.vez = (sala.vez + 1) % sala.modo.lugares();
            Jogador proximo = sala.porAssento(sala.vez);
            if (!sala.cava.isEmpty() || jogavel(sala, proximo)) {
                marcarPrazo(sala);
                return;
            }
            sala.evento(proximo.nome + " passou automaticamente");
        } while (true);
    }

    private void marcarPrazo(Sala sala) {
        Jogador jogador = sala.porAssento(sala.vez);
        long duracao = jogador.bot ? ESPERA_MAQUINA_MS : PRAZO_JOGADOR_MS;
        sala.prazoTurno = relogio.getAsLong() + duracao;
    }

    public boolean tratarTurnoAutomatico(Sala sala, long agora) {
        if (sala.fase != Fase.JOGANDO || sala.prazoTurno == 0 || agora < sala.prazoTurno)
            return false;

        if (sala.aguardandoDenuncia()) {
            Resenha.Revisao revisao = sala.resenha.revisao;
            if (revisao.mesaFechada()) {
                fechada(sala, revisao.assento());
            } else {
                Jogador vencedor = sala.porAssento(revisao.assento());
                concluirRodada(sala, vencedor, revisao.pontos(), revisao.motivo(), vencedor.assento);
            }
            return true;
        }

        Jogador jogador = sala.porAssento(sala.vez);
        if (!jogador.bot)
            sala.evento(jogador.nome + " esgotou o tempo");

        if (podeComprar(sala, jogador) && !comprar(sala, jogador))
            return true;

        List<Peca> candidatas = jogador.mao.stream()
                .filter(peca -> !ladosComEncaixe(sala, peca).isEmpty()).toList();
        if (candidatas.isEmpty() && sala.resenha()) {
            sala.evento(jogador.nome + " passou automaticamente por falta de encaixe");
            avancarEResolver(sala, jogador.assento);
            return true;
        }
        Peca peca = jogador.bot
                ? candidatas.stream().max(Comparator.comparingInt(Peca::soma))
                        .orElseThrow()
                : candidatas.get(sorteio.nextInt(candidatas.size()));
        List<Lado> lados = ladosComEncaixe(sala, peca);
        Lado lado = lados.get(jogador.bot ? 0 : sorteio.nextInt(lados.size()));
        jogar(sala, jogador, peca, lado);
        return true;
    }

    private void concluirRodada(Sala sala, Jogador vencedor, int pontos, String motivo, int abridor) {
        if (vencedor != null) {
            int lado = sala.modo.ladoNoPlacar(vencedor.assento);
            sala.pontos[lado] += pontos;
            sala.evento(vencedor.nome + " venceu a rodada: " + motivo + " (" + pontos
                    + (pontos == 1 ? " ponto)" : " pontos)"));
            if (sala.pontos[lado] >= PONTOS_PARA_VENCER) {
                encerrar(sala, lado, motivo + " · atingiu " + PONTOS_PARA_VENCER + " pontos");
                return;
            }
        } else {
            sala.evento("Rodada empatada: " + motivo);
        }
        novaRodada(sala, abridor, vencedor != null);
    }

    private int somaDaMao(Jogador jogador) {
        return jogador.mao.stream().mapToInt(Peca::soma).sum();
    }

    private void fechada(Sala sala, int fechador) {
        List<Jogador> ativos = jogadoresAtivos(sala);
        int menor = ativos.stream().mapToInt(this::somaDaMao).min().orElseThrow();
        Map<Integer, Jogador> menoresPorLado = new LinkedHashMap<>();
        for (Jogador jogador : ativos) {
            int soma = somaDaMao(jogador);
            sala.evento(jogador.nome + ": " + soma + " pontos nas peças");
            if (soma == menor)
                menoresPorLado.putIfAbsent(sala.modo.ladoNoPlacar(jogador.assento), jogador);
        }
        if (menoresPorLado.size() > 1)
            menoresPorLado.remove(sala.modo.ladoNoPlacar(fechador));
        Jogador vencedor = menoresPorLado.size() == 1 ? menoresPorLado.values().iterator().next() : null;
        int abridor = vencedor == null ? (fechador + 1) % sala.modo.lugares() : vencedor.assento;
        concluirRodada(sala, vencedor, 3, "JOGO FECHADO (menor soma individual)", abridor);
    }

    public void encerrar(Sala sala, int vencedor, String motivo) {
        sala.fase = Fase.FINALIZADA;
        sala.vencedor = vencedor;
        sala.resultado = motivo;
        String desfecho = vencedor < 0 ? "Sem vencedor"
                : sala.modo == Modo.DUPLAS ? "Dupla " + (vencedor == 0 ? "A" : "B") + " venceu"
                : sala.porAssento(vencedor).nome + " venceu";
        sala.evento(desfecho + ". " + motivo);
    }
}
