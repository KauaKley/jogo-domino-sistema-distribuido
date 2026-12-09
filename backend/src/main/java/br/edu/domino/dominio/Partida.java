package br.edu.domino.dominio;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.function.LongSupplier;

public final class Partida {
    private static final int PONTOS_PARA_VENCER = 3;
    private static final long PRAZO_JOGADOR_MS = 120_000;
    private static final long ESPERA_MAQUINA_MS = 5_000;

    private final LongSupplier relogio;
    private final Random sorteio = new Random();

    public Partida(LongSupplier relogio) {
        this.relogio = relogio;
    }

    public void jogar(Sala sala, Jogador jogador, Peca solicitada, Lado lado) {
        if (sala.fase != Fase.JOGANDO)
            throw new AcaoInvalida("A partida está pausada ou não começou");

        if (jogador.assento != sala.vez)
            throw new AcaoInvalida("Não é a sua vez");

        if (!solicitada.valida())
            throw new AcaoInvalida("Peça inválida");
        Peca peca = jogador.mao.stream().filter(solicitada::equivale).findFirst()
                .orElseThrow(() -> new AcaoInvalida("Peça não pertence à mão"));
        int antigaEsq = sala.esquerda, antigaDir = sala.direita;
        if (sala.mesa.isEmpty()) {
            if (ladosPossiveis(sala, peca).isEmpty())
                throw new AcaoInvalida("A primeira peça deve ser [1|1]");
            sala.mesa.add(peca);
            sala.esquerda = peca.a();
            sala.direita = peca.b();
        } else if (lado == Lado.ESQUERDA) {
            if (!peca.contem(sala.esquerda))
                throw new AcaoInvalida("Peça não encaixa na esquerda");
            int externo = peca.outroValor(sala.esquerda);
            sala.mesa.add(0, new Peca(externo, sala.esquerda));
            sala.indiceAbertura++;
            sala.esquerda = externo;
        } else if (lado == Lado.DIREITA) {
            if (!peca.contem(sala.direita))
                throw new AcaoInvalida("Peça não encaixa na direita");
            int externo = peca.outroValor(sala.direita);
            sala.mesa.add(new Peca(sala.direita, externo));
            sala.direita = externo;
        } else {
            throw new AcaoInvalida("Informe ESQUERDA ou DIREITA");
        }
        jogador.mao.remove(peca);
        sala.evento(jogador.nome + " jogou " + peca + " na " + (sala.mesa.size() == 1 ? "abertura" : lado));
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
            concluirRodada(sala, jogador, pontos, tipo, jogador.assento);
        } else {
            avancar(sala, jogador.assento);
        }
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
        sala.vencedor = -1;
        sala.resultado = "";
        sala.inicioPausa = 0;
        sala.eventos.clear();
        sala.fase = Fase.JOGANDO;
        novaRodada(sala, -1);
    }

    private void novaRodada(Sala sala, int abridor) {
        sala.rodada++;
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
        int totalDistribuido = lugares * porJogador;
        do {
            Collections.shuffle(baralho, sorteio);
        } while (!distribuicaoValida(baralho, lugares, totalDistribuido, sala.rodada == 1));
        for (Jogador jogador : sala.jogadores)
            jogador.mao.clear();
        for (int indice = 0; indice < totalDistribuido; indice++)
            sala.porAssento(indice % lugares).mao.add(baralho.get(indice));
        sala.cava.clear();
        if (sala.comCava)
            sala.cava.addAll(baralho.subList(totalDistribuido, baralho.size()));

        if (abridor >= 0) {
            sala.vez = abridor;
        } else {
            sala.vez = sala.jogadores.stream().filter(jogador -> jogador.mao.stream().anyMatch(this::buchaDeUm))
                    .findFirst().orElseThrow().assento;
        }
        marcarPrazo(sala);
        sala.evento("Rodada " + sala.rodada + " iniciada. " + sala.porAssento(sala.vez).nome + " começa");
    }

    private boolean buchaDeUm(Peca peca) {
        return peca.bucha() && peca.contem(1);
    }

    private boolean distribuicaoValida(List<Peca> baralho, int lugares, int total, boolean primeiraRodada) {
        int[] buchas = new int[lugares];
        boolean temAbertura = !primeiraRodada;
        for (int indice = 0; indice < total; indice++) {
            Peca peca = baralho.get(indice);
            if (peca.bucha() && ++buchas[indice % lugares] == 5)
                return false;
            temAbertura |= buchaDeUm(peca);
        }
        return temAbertura;
    }

    public List<Lado> ladosPossiveis(Sala sala, Peca peca) {
        if (sala.mesa.isEmpty()) {
            boolean aberturaValida = sala.rodada != 1 || buchaDeUm(peca);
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
        return jogador.mao.stream().anyMatch(peca -> !ladosPossiveis(sala, peca).isEmpty());
    }

    public boolean podeComprar(Sala sala, Jogador jogador) {
        return sala.fase == Fase.JOGANDO && sala.vez == jogador.assento
                && sala.comCava && !sala.cava.isEmpty() && !jogavel(sala, jogador);
    }

    public boolean comprar(Sala sala, Jogador jogador) {
        if (!podeComprar(sala, jogador))
            throw new AcaoInvalida("Você só pode comprar na sua vez e sem peça que encaixe");
        Peca comprada = sala.cava.remove(sala.cava.size() - 1);
        jogador.mao.add(comprada);
        sala.evento(jogador.nome + " comprou uma peça");
        if (!ladosPossiveis(sala, comprada).isEmpty())
            return true;
        sala.evento(jogador.nome + " comprou sem encaixe e passou a vez");
        avancar(sala, jogador.assento);
        return false;
    }

    private void avancar(Sala sala, int assento) {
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

        Jogador jogador = sala.porAssento(sala.vez);
        if (!jogador.bot)
            sala.evento(jogador.nome + " esgotou o tempo");

        if (podeComprar(sala, jogador) && !comprar(sala, jogador))
            return true;

        List<Peca> candidatas = jogador.mao.stream()
                .filter(peca -> !ladosPossiveis(sala, peca).isEmpty()).toList();
        Peca peca = jogador.bot
                ? candidatas.stream().max(Comparator.comparingInt(Peca::soma))
                        .orElseThrow()
                : candidatas.get(sorteio.nextInt(candidatas.size()));
        List<Lado> lados = ladosPossiveis(sala, peca);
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
        novaRodada(sala, abridor);
    }

    private int somaDaMao(Jogador jogador) {
        return jogador.mao.stream().mapToInt(Peca::soma).sum();
    }

    private void fechada(Sala sala, int fechador) {
        int menor = sala.jogadores.stream().mapToInt(this::somaDaMao).min().orElseThrow();
        Map<Integer, Jogador> menoresPorLado = new LinkedHashMap<>();
        for (Jogador jogador : sala.jogadores) {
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
