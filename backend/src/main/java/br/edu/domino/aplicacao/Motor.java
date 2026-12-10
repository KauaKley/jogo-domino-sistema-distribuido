package br.edu.domino.aplicacao;

import br.edu.domino.dominio.AcaoInvalida;
import br.edu.domino.dominio.Fase;
import br.edu.domino.dominio.Jogador;
import br.edu.domino.dominio.Partida;
import br.edu.domino.dominio.Sala;
import java.util.Locale;
import java.util.function.LongSupplier;

public final class Motor {
    private final LongSupplier relogio;
    private final Partida partidas;
    private final Salas salas;
    private Estado estado = new Estado();

    public Motor() {
        this(System::currentTimeMillis);
    }

    public Motor(LongSupplier relogio) {
        this.relogio = relogio;
        this.partidas = new Partida(relogio);
        this.salas = new Salas(partidas, relogio);
    }

    public record Resultado(boolean ok, String mensagem, VisaoSala estado) {
        public static Resultado falha(String mensagem) {
            return new Resultado(false, mensagem, null);
        }
    }

    public Resultado executar(Comando comando) {
        try {
            if (comando instanceof Comando.Criar criar) {
                Salas.Criacao criacao = salas.criar(estado, criar);
                return sucesso(criacao.mensagem(), criacao.sala(), criar.jogador());
            }
            Comando.NaSala pedido = (Comando.NaSala) comando;
            Sala sala = sala(pedido.sala());
            if (sala == null)
                throw new AcaoInvalida("Sala inexistente");
            return sucesso(executarNaSala(sala, pedido), sala, pedido.jogador());
        } catch (AcaoInvalida erro) {
            return Resultado.falha(erro.getMessage());
        }
    }

    private String executarNaSala(Sala sala, Comando.NaSala comando) {
        if (comando instanceof Comando.Entrar entrar)
            return salas.entrar(sala, entrar.jogador(), entrar.nome());
        Jogador jogador = salas.registrarSinal(sala, comando.jogador());
        if (comando instanceof Comando.Simples simples) {
            return switch (simples.acao()) {
                case ESTADO -> "Estado atualizado";
                case SAIR -> salas.sair(estado, sala, jogador);
                case PRONTO -> {
                    exigirPartidaNaoFinalizada(sala);
                    yield salas.confirmarPronto(sala, jogador);
                }
            };
        }
        if (comando instanceof Comando.Revanche revanche)
            return salas.confirmarRevanche(sala, jogador, revanche.partida());
        if (comando instanceof Comando.Denunciar denunciar)
            return partidas.denunciar(sala, jogador, denunciar.jogada());
        return executarOperacao(sala, jogador, (Comando.Operacao) comando);
    }

    private String executarOperacao(Sala sala, Jogador jogador, Comando.Operacao operacao) {
        String identificador = operacao.identificador();
        if (sala.operacaoProcessada(jogador, identificador))
            return "Operação já processada";
        exigirPartidaNaoFinalizada(sala);
        boolean identificada = identificador != null && !identificador.isBlank();
        if (jogador.assento() == sala.vez() && partidas.tratarTurnoAutomatico(sala, relogio.getAsLong())) {
            if (identificada)
                sala.registrarOperacao(jogador, identificador);
            return "Tempo esgotado. Turno resolvido automaticamente.";
        }
        if (!identificada)
            throw new AcaoInvalida("Identificador da operação obrigatório");

        String mensagem;
        if (operacao instanceof Comando.Jogar jogar) {
            partidas.jogar(sala, jogador, jogar.peca(), jogar.lado());
            mensagem = "Jogada aceita";
        } else if (operacao instanceof Comando.Passar) {
            partidas.passar(sala, jogador);
            mensagem = "Você passou a vez";
        } else {
            mensagem = partidas.comprar(sala, jogador)
                    ? "Peça comprada"
                    : "A peça comprada não encaixou. Sua vez terminou.";
        }
        sala.registrarOperacao(jogador, identificador);
        return mensagem;
    }

    private void exigirPartidaNaoFinalizada(Sala sala) {
        if (sala.fase() == Fase.FINALIZADA)
            throw new AcaoInvalida("Partida finalizada");
    }

    private Resultado sucesso(String mensagem, Sala sala, String jogador) {
        return new Resultado(true, mensagem, VisaoSala.paraJogador(sala, jogador, partidas, relogio.getAsLong()));
    }

    Sala sala(String codigo) {
        return estado.salas.get(codigo.toUpperCase(Locale.ROOT));
    }

    public boolean processarTurnosAutomaticos() {
        boolean mudou = false;
        long agora = relogio.getAsLong();
        for (Sala sala : estado.salas.values())
            mudou |= partidas.tratarTurnoAutomatico(sala, agora);
        return mudou;
    }

    public boolean verificarAusencias() {
        return salas.verificarAusencias(estado);
    }

    public void reiniciarRelogios() {
        salas.reiniciarRelogios(estado);
    }

    public Estado estadoParaReplicacao(long versao) {
        estado.versao = versao;
        return estado;
    }

    public void restaurarEstado(Estado estado) {
        this.estado = estado;
    }
}
