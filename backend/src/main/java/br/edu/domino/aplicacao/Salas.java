package br.edu.domino.aplicacao;

import br.edu.domino.dominio.AcaoInvalida;
import br.edu.domino.dominio.Fase;
import br.edu.domino.dominio.Jogador;
import br.edu.domino.dominio.Modo;
import br.edu.domino.dominio.Partida;
import br.edu.domino.dominio.Sala;
import java.util.Iterator;
import java.util.Locale;
import java.util.UUID;
import java.util.function.LongSupplier;

final class Salas {
    record Criacao(Sala sala, String mensagem) {
    }

    private final Partida partidas;
    private final LongSupplier relogio;

    Salas(Partida partidas, LongSupplier relogio) {
        this.partidas = partidas;
        this.relogio = relogio;
    }

    Criacao criar(Estado estado, Comando.Criar comando) {
        validarIdentidade(comando.jogador(), comando.nome());
        if (comando.resenha() && comando.solo())
            throw new AcaoInvalida("Resenha só está disponível em salas online");
        if (comando.comCava() && comando.modo() == Modo.DUPLAS)
            throw new AcaoInvalida("Cava disponível no duelo e no trio");
        String codigo;
        do {
            codigo = UUID.randomUUID().toString().substring(0, 6).toUpperCase(Locale.ROOT);
        } while (estado.salas.containsKey(codigo));
        Sala sala = new Sala(codigo, comando.modo(), comando.comCava(), comando.solo(), comando.resenha());
        String entrada = entrar(sala, comando.jogador(), comando.nome());
        estado.salas.put(codigo, sala);
        if (!sala.solo())
            return new Criacao(sala, entrada);

        sala.porId(comando.jogador()).confirmarPronto();
        for (int numero = 1; numero < sala.modo().lugares(); numero++)
            sala.adicionarJogador(new Jogador(UUID.randomUUID().toString(), "Máquina " + numero, true, 0));
        partidas.iniciarComNovosAssentos(sala);
        return new Criacao(sala, "Partida iniciada");
    }

    private static void validarIdentidade(String id, String nome) {
        if (id == null || id.isBlank() || nome == null || nome.isBlank())
            throw new AcaoInvalida("Nome e identificador obrigatórios");
    }

    Jogador registrarSinal(Sala sala, String id) {
        Jogador jogador = sala.porId(id);
        if (jogador == null || jogador.bot() || jogador.saiu())
            throw new AcaoInvalida("Jogador não pertence à sala");
        jogador.registrarSinal(relogio.getAsLong());
        return jogador;
    }

    String sair(Estado estado, Sala sala, Jogador jogador) {
        if (sala.solo()) {
            estado.salas.remove(sala.id());
        } else if (sala.fase() == Fase.AGUARDANDO) {
            sala.removerJogador(jogador);
            sala.evento(jogador.nome() + " saiu");
        } else {
            sala.registrarSaida(jogador);
            if (sala.fase() != Fase.FINALIZADA)
                partidas.encerrar(sala, vencedorPorAusencia(sala, jogador), "Abandono de " + jogador.nome());
        }
        return "Saída registrada";
    }

    String confirmarPronto(Sala sala, Jogador jogador) {
        if (sala.fase() != Fase.AGUARDANDO)
            throw new AcaoInvalida("Partida já começou");
        jogador.confirmarPronto();
        sala.evento(jogador.nome() + " está pronto");
        if (sala.jogadores().size() == sala.modo().lugares() && sala.jogadores().stream().allMatch(Jogador::pronto))
            partidas.iniciarComNovosAssentos(sala);
        return "Pronto confirmado";
    }

    String entrar(Sala sala, String id, String nome) {
        validarIdentidade(id, nome);
        Jogador existente = sala.porId(id);
        if (existente != null) {
            if (existente.bot() || existente.saiu())
                throw new AcaoInvalida("Sala indisponível");
            existente.registrarSinal(relogio.getAsLong());
            return "Reconectado";
        }
        if (sala.fase() != Fase.AGUARDANDO || sala.jogadores().size() >= sala.modo().lugares())
            throw new AcaoInvalida("Sala indisponível");
        Jogador jogador = new Jogador(id, nome.substring(0, Math.min(32, nome.length())), false, relogio.getAsLong());
        sala.adicionarJogador(jogador);
        sala.evento(jogador.nome() + " entrou");
        return "Entrada confirmada";
    }

    String confirmarRevanche(Sala sala, Jogador jogador, String partida) {
        if (sala.fase() != Fase.FINALIZADA || !Integer.toString(sala.partida()).equals(partida))
            throw new AcaoInvalida("Esta partida não está aguardando revanche");
        if (!sala.revancheDisponivel())
            throw new AcaoInvalida("Um jogador saiu da sala");

        sala.limparConfirmacoesAusentes(relogio.getAsLong());
        sala.confirmarRevanche(jogador);
        if (sala.todosConfirmaramRevanche()) {
            sala.prepararRevanche();
            partidas.iniciar(sala);
            return "Revanche iniciada";
        }
        return "Revanche confirmada";
    }

    private int vencedorPorAusencia(Sala sala, Jogador ausente) {
        return switch (sala.modo()) {
            case DUPLAS -> 1 - ausente.assento() % 2;
            case DUELO -> 1 - ausente.assento();
            case TRIO -> -1;
        };
    }

    boolean verificarAusencias(Estado estado) {
        boolean mudou = false;
        long agora = relogio.getAsLong();
        long limite = agora - 60_000;
        Iterator<Sala> salas = estado.salas.values().iterator();
        while (salas.hasNext()) {
            Sala sala = salas.next();
            if (sala.solo() && sala.jogadores().stream()
                    .noneMatch(jogador -> !jogador.bot() && !jogador.ausenteDesde(limite))) {
                salas.remove();
                mudou = true;
                continue;
            }
            if (sala.fase() == Fase.FINALIZADA) {
                mudou |= sala.limparConfirmacoesAusentes(agora);
            } else if (sala.fase() == Fase.AGUARDANDO) {
                mudou |= sala.removerAusentes(limite);
            } else {
                Jogador expirado = sala.jogadores().stream()
                        .filter(jogador -> jogador.ausenteDesde(limite)).findFirst().orElse(null);
                if (expirado != null) {
                    partidas.encerrar(sala, vencedorPorAusencia(sala, expirado), "Desconexão de " + expirado.nome());
                    mudou = true;
                } else {
                    boolean pausa = sala.jogadores().stream().anyMatch(jogador -> !jogador.conectado(agora));
                    mudou |= sala.atualizarPausa(pausa, agora);
                }
            }
        }
        return mudou;
    }

    void reiniciarRelogios(Estado estado) {
        long agora = relogio.getAsLong();
        for (Sala sala : estado.salas.values())
            for (Jogador jogador : sala.jogadores())
                jogador.registrarSinal(agora);
    }
}
