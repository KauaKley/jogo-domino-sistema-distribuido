package br.edu.domino.dominio;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class Sala {
    String id, resultado = "";
    Fase fase = Fase.AGUARDANDO;
    List<Jogador> jogadores = new ArrayList<>();
    Modo modo = Modo.DUPLAS;
    boolean comCava, solo;
    Resenha resenha;
    List<Peca> cava = new ArrayList<>();
    List<Peca> mesa = new ArrayList<>();
    List<String> eventos = new ArrayList<>();
    int esquerda = -1, direita = -1, vez = -1, rodada = 0;
    int[] pontos = { 0, 0 };
    int partida = 1;
    Set<String> confirmacoesRevanche = new HashSet<>();
    int indiceAbertura;
    long prazoTurno, inicioPausa;
    int vencedor = -1;
    long versao = 0;
    Map<String, Boolean> operacoes = new HashMap<>();

    Sala() {
    }

    public Sala(String id, Modo modo, boolean comCava, boolean solo, boolean resenha) {
        this.id = id;
        this.modo = modo;
        this.comCava = comCava;
        this.solo = solo;
        if (resenha) this.resenha = new Resenha();
    }

    public String id() { return id; }
    public Fase fase() { return fase; }
    public Modo modo() { return modo; }
    public boolean solo() { return solo; }
    public boolean resenha() { return resenha != null; }

    public boolean suspenso(Jogador jogador) {
        return resenha() && resenha.suspenso(jogador, rodada);
    }

    public int passesRestantes(Jogador jogador) {
        return resenha() && jogador != null ? resenha.passesRestantes(jogador) : 0;
    }

    public int gatosRestantes(Jogador jogador) {
        return resenha() && jogador != null ? resenha.gatosRestantes(jogador) : 0;
    }

    public boolean aguardandoDenuncia() {
        return resenha() && resenha.revisao != null;
    }

    public boolean podeDenunciar(Jogador jogador) {
        return resenha() && fase == Fase.JOGANDO && jogador != null
                && resenha.ultimaJogada != null && jogador.assento != resenha.ultimaJogada.assento();
    }

    public String jogadaDenunciavel(Jogador jogador) {
        return podeDenunciar(jogador) ? resenha.ultimaJogada.id() : null;
    }

    public boolean comCava() { return comCava; }
    public int cavaRestante() { return cava.size(); }
    public int rodada() { return rodada; }
    public int partida() { return partida; }
    public int vez() { return vez; }
    public int esquerda() { return esquerda; }
    public int direita() { return direita; }
    public int indiceAbertura() { return indiceAbertura; }
    public int vencedor() { return vencedor; }
    public String resultado() { return resultado; }
    public List<Peca> mesa() { return List.copyOf(mesa); }
    public List<Jogador> jogadores() { return List.copyOf(jogadores); }
    public List<String> eventos() { return List.copyOf(eventos); }
    public int[] pontos() { return pontos.clone(); }

    public Jogador porId(String id) {
        return jogadores.stream().filter(jogador -> jogador.id.equals(id)).findFirst().orElse(null);
    }

    public Jogador porAssento(int numeroAssento) {
        return jogadores.stream().filter(jogador -> jogador.assento == numeroAssento).findFirst().orElse(null);
    }

    public void adicionarJogador(Jogador jogador) {
        jogadores.add(jogador);
    }

    public void removerJogador(Jogador jogador) {
        jogadores.remove(jogador);
    }

    public boolean removerAusentes(long limite) {
        return jogadores.removeIf(jogador -> jogador.ausenteDesde(limite));
    }

    public void registrarSaida(Jogador jogador) {
        jogador.saiu = true;
        confirmacoesRevanche.remove(jogador.id);
    }

    public boolean revancheDisponivel() {
        return jogadores.stream().noneMatch(Jogador::saiu);
    }

    public void confirmarRevanche(Jogador jogador) {
        confirmacoesRevanche.add(jogador.id);
    }

    public boolean confirmouRevanche(String idJogador) {
        return confirmacoesRevanche.contains(idJogador);
    }

    public int confirmadosRevanche() {
        return confirmacoesRevanche.size();
    }

    public boolean limparConfirmacoesAusentes(long agora) {
        return confirmacoesRevanche.removeIf(idJogador -> !porId(idJogador).conectado(agora));
    }

    public boolean todosConfirmaramRevanche() {
        return jogadores.stream().allMatch(jogador -> jogador.bot || confirmouRevanche(jogador.id));
    }

    public void prepararRevanche() {
        partida++;
        confirmacoesRevanche.clear();
    }

    public boolean operacaoProcessada(Jogador jogador, String identificador) {
        return operacoes.containsKey(chaveOperacao(jogador, identificador));
    }

    public void registrarOperacao(Jogador jogador, String identificador) {
        operacoes.put(chaveOperacao(jogador, identificador), true);
    }

    private String chaveOperacao(Jogador jogador, String identificador) {
        return jogador.id + ":" + identificador;
    }

    public Long tempoRestante(long agora) {
        if (prazoTurno == 0 || fase == Fase.FINALIZADA)
            return null;
        long referencia = fase == Fase.PAUSADA ? inicioPausa : agora;
        return Math.max(0L, prazoTurno - referencia);
    }

    public boolean atualizarPausa(boolean pausa, long agora) {
        Fase nova = pausa ? Fase.PAUSADA : Fase.JOGANDO;
        if (fase == nova)
            return false;
        fase = nova;
        if (pausa) {
            inicioPausa = agora;
        } else {
            if (prazoTurno > 0 && inicioPausa > 0)
                prazoTurno += agora - inicioPausa;
            inicioPausa = 0;
        }
        evento(pausa ? "Partida pausada por desconexão" : "Todos reconectados. Partida retomada");
        return true;
    }

    public void evento(String mensagemEvento) {
        eventos.add(mensagemEvento);
        if (eventos.size() > 80)
            eventos.remove(0);
    }
}
