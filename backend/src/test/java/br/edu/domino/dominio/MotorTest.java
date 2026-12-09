package br.edu.domino.dominio;

import br.edu.domino.aplicacao.Comando;
import br.edu.domino.aplicacao.Motor;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import java.util.*;

class MotorTest {
    @Test
    void quatroJogadoresEPrimeiraBucha() {
        Motor motor = new Motor();
        String sala = motor.executar(new Comando.Criar("a", "Ana", Modo.DUPLAS, false, false)).estado().sala();
        for (String id : List.of("b", "c", "d"))
            assertTrue(motor.executar(new Comando.Entrar(sala, id, id)).ok());
        for (String id : List.of("a", "b", "c", "d"))
            assertTrue(motor.executar(new Comando.Simples(sala, id, Comando.Acao.PRONTO)).ok());
        Sala salaCriada = motor.estadoParaReplicacao(0).sala(sala);
        assertEquals(Fase.JOGANDO, salaCriada.fase);
        assertEquals(4, salaCriada.jogadores.size());
        assertEquals(28, salaCriada.jogadores.stream().mapToInt(jogador -> jogador.mao.size()).sum());
        Jogador abridor = salaCriada.porAssento(salaCriada.vez);
        assertTrue(abridor.mao.stream().anyMatch(peca -> peca.a() == 1 && peca.b() == 1));
        assertFalse(motor.executar(new Comando.Jogar(sala, abridor.id, "teste", new Peca(0, 0), Lado.DIREITA)).ok());
        assertTrue(motor.executar(new Comando.Jogar(sala, abridor.id, "teste", new Peca(1, 1), Lado.DIREITA)).ok());
        assertEquals(1, salaCriada.mesa.size());
        assertEquals(1, salaCriada.esquerda);
        assertEquals(1, salaCriada.direita);
        assertEquals(27, salaCriada.jogadores.stream().mapToInt(jogador -> jogador.mao.size()).sum());
        assertEquals(1, salaCriada.mesa.size());
        assertTrue(motor.executar(new Comando.Jogar(sala, abridor.id, "teste", new Peca(1, 1), Lado.DIREITA)).ok());
        assertEquals(1, salaCriada.mesa.size());
    }

    @Test
    void naoRevelaMaoDosOutros() {
        Motor motor = new Motor();
        String sala = motor.executar(new Comando.Criar("a", "Ana", Modo.DUPLAS, false, false)).estado().sala();
        for (String id : List.of("b", "c", "d"))
            motor.executar(new Comando.Entrar(sala, id, id));
        for (String id : List.of("a", "b", "c", "d"))
            motor.executar(new Comando.Simples(sala, id, Comando.Acao.PRONTO));
        var jogadores = motor.executar(new Comando.Simples(sala, "a", Comando.Acao.ESTADO)).estado().jogadores();
        assertEquals(1, jogadores.stream().filter(jogador -> jogador.mao() != null).count());
    }
}
