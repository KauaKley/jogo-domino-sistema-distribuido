package br.edu.domino.infraestrutura;

import br.edu.domino.aplicacao.Comando;
import br.edu.domino.aplicacao.Estado;
import br.edu.domino.aplicacao.Motor;
import br.edu.domino.dominio.AcaoInvalida;
import br.edu.domino.dominio.Lado;
import br.edu.domino.dominio.Modo;
import br.edu.domino.dominio.Peca;
import com.google.gson.Gson;

import br.edu.domino.rpc.*;
import io.grpc.*;
import io.grpc.stub.StreamObserver;
import java.util.concurrent.*;
import java.util.concurrent.locks.ReentrantLock;

public class Servidor {
    private static final Gson JSON = new Gson();
    static final ReentrantLock LOCK = new ReentrantLock();
    static final Motor MOTOR = new Motor();
    static volatile boolean ativo;
    static volatile long ultimoPulso = System.currentTimeMillis();
    static volatile boolean recebeuPulso = false;
    static volatile String epoca = "";
    static ManagedChannel canal;
    static JogoGrpc.JogoBlockingStub par;
    static long versao = 0;
    private static boolean parIndisponivel;

    public static void main(String[] args) throws Exception {
        String papel = args.length > 0 ? args[0] : "principal";
        int porta = args.length > 1 ? Integer.parseInt(args[1]) : 50051;
        String destino = args.length > 2 ? args[2] : "localhost:50052";
        ativo = papel.equalsIgnoreCase("principal");
        epoca = ativo ? java.util.UUID.randomUUID().toString() : "";
        canal = ManagedChannelBuilder.forTarget(destino).usePlaintext().build();
        par = JogoGrpc.newBlockingStub(canal);
        Server servidor = ServerBuilder.forPort(porta).addService(new Servico()).build().start();
        System.out.println("Servidor " + papel + " na porta " + porta + "; par=" + destino);
        ScheduledExecutorService tarefas = Executors.newSingleThreadScheduledExecutor();
        tarefas.scheduleAtFixedRate(() -> {
            LOCK.lock();
            try {
                if (ativo) {
                    boolean mudou = MOTOR.verificarAusencias();
                    if (MOTOR.processarTurnosAutomaticos() || mudou)
                        replicar();
                    try {
                        par.withDeadlineAfter(1200, TimeUnit.MILLISECONDS)
                                .pulso(PulsoPedido.newBuilder().setEpoca(epoca).build());
                        registrarParDisponivel();
                    } catch (StatusRuntimeException erro) {
                        registrarFalhaDoPar("pulso", erro);
                    }
                } else if (!papel.equalsIgnoreCase("principal") && recebeuPulso
                        && System.currentTimeMillis() - ultimoPulso > 4500) {
                    ativo = true;
                    epoca = java.util.UUID.randomUUID().toString();
                    MOTOR.reiniciarRelogios();
                    System.out.println("Reserva promovido para ativo. Época " + epoca);
                }
            } finally {
                LOCK.unlock();
            }
        }, 1, 1, TimeUnit.SECONDS);
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            tarefas.shutdownNow();
            servidor.shutdownNow();
            canal.shutdownNow();
        }));
        servidor.awaitTermination();
    }

    private static void replicar() {
        String instantaneo = JSON.toJson(MOTOR.estadoParaReplicacao(++versao));
        try {
            Confirmacao confirmacaoReplica = par.withDeadlineAfter(1800, TimeUnit.MILLISECONDS).replicar(Instantaneo.newBuilder()
                    .setJson(instantaneo).setVersao(versao).setEpoca(epoca).build());
            registrarParDisponivel();
            if (!confirmacaoReplica.getOk())
                System.err.println("Réplica rejeitada: " + confirmacaoReplica.getMensagem());
        } catch (StatusRuntimeException erro) {
            registrarFalhaDoPar("replicação", erro);
        }
    }

    private static void registrarFalhaDoPar(String operacao, StatusRuntimeException erro) {
        if (!parIndisponivel) {
            parIndisponivel = true;
            System.err.println("Par indisponível durante " + operacao + ": " + erro.getMessage()
                    + ". Servidor ativo segue atendendo sem redundância.");
        }
    }

    private static void registrarParDisponivel() {
        if (parIndisponivel) {
            parIndisponivel = false;
            System.out.println("Comunicação com o par restabelecida.");
        }
    }

    static Comando comando(Pedido pedido) {
        String sala = pedido.getSala();
        String jogador = pedido.getJogador();
        String operacao = pedido.getOperacao();
        return switch (pedido.getAcao()) {
            case "CRIAR" -> new Comando.Criar(jogador, pedido.getNome(), modo(pedido.getModo()),
                    pedido.getComCava(), pedido.getSolo(), pedido.getResenha());
            case "ENTRAR" -> new Comando.Entrar(sala, jogador, pedido.getNome());
            case "ESTADO" -> new Comando.Simples(sala, jogador, Comando.Acao.ESTADO);
            case "SAIR" -> new Comando.Simples(sala, jogador, Comando.Acao.SAIR);
            case "PRONTO" -> new Comando.Simples(sala, jogador, Comando.Acao.PRONTO);
            case "REVANCHE" -> new Comando.Revanche(sala, jogador, operacao);
            case "DENUNCIAR" -> new Comando.Denunciar(sala, jogador, operacao);
            case "PASSAR" -> new Comando.Passar(sala, jogador, operacao);
            case "COMPRAR" -> new Comando.Comprar(sala, jogador, operacao);
            case "JOGAR" -> new Comando.Jogar(sala, jogador, operacao, new Peca(pedido.getA(), pedido.getB()),
                    lado(pedido.getLado()));
            default -> throw new AcaoInvalida("Ação desconhecida");
        };
    }

    private static Modo modo(String valor) {
        try {
            return valor.isBlank() ? Modo.DUPLAS : Modo.valueOf(valor);
        } catch (IllegalArgumentException erro) {
            throw new AcaoInvalida("Modo inválido");
        }
    }

    private static Lado lado(String valor) {
        return switch (valor) {
            case "ESQUERDA" -> Lado.ESQUERDA;
            case "DIREITA" -> Lado.DIREITA;
            default -> null;
        };
    }

    static class Servico extends JogoGrpc.JogoImplBase {
        @Override
        public void executar(Pedido pedido, StreamObserver<Resposta> obs) {
            LOCK.lock();
            try {
                if (!ativo) {
                    obs.onNext(Resposta.newBuilder().setSucesso(false).setMensagem("SERVIDOR_RESERVA").build());
                    obs.onCompleted();
                    return;
                }
                Motor.Resultado resultadoAcao;
                try {
                    resultadoAcao = MOTOR.executar(comando(pedido));
                } catch (AcaoInvalida erro) {
                    resultadoAcao = Motor.Resultado.falha(erro.getMessage());
                }

                if (resultadoAcao.ok())
                    Servidor.replicar();
                obs.onNext(Resposta.newBuilder().setSucesso(resultadoAcao.ok()).setMensagem(resultadoAcao.mensagem()).setDadosJson(resultadoAcao.ok() ? JSON.toJson(resultadoAcao.estado()) : "{}")
                        .setVersao(versao).build());
                obs.onCompleted();
            } catch (Exception erro) {
                obs.onError(Status.INTERNAL.withDescription(erro.getMessage()).asRuntimeException());
            } finally {
                LOCK.unlock();
            }
        }

        @Override
        public void replicar(Instantaneo instantaneoRecebido, StreamObserver<Confirmacao> obs) {
            LOCK.lock();
            try {
                boolean ok = !ativo && instantaneoRecebido.getVersao() >= versao;
                if (ok) {
                    MOTOR.restaurarEstado(JSON.fromJson(instantaneoRecebido.getJson(), Estado.class));
                    versao = instantaneoRecebido.getVersao();
                    epoca = instantaneoRecebido.getEpoca();
                    ultimoPulso = System.currentTimeMillis();
                    recebeuPulso = true;
                }
                obs.onNext(Confirmacao.newBuilder().setOk(ok)
                        .setMensagem(ok ? "OK" : "Não aceito: ativo ou versão antiga").build());
                obs.onCompleted();
            } finally {
                LOCK.unlock();
            }
        }

        @Override
        public void pulso(PulsoPedido pedidoPulso, StreamObserver<Confirmacao> obs) {
            LOCK.lock();
            try {
                boolean ok = !ativo;
                if (ok) {
                    ultimoPulso = System.currentTimeMillis();
                    epoca = pedidoPulso.getEpoca();
                }
                obs.onNext(Confirmacao.newBuilder().setOk(ok).build());
                obs.onCompleted();
            } finally {
                LOCK.unlock();
            }
        }
    }
}
