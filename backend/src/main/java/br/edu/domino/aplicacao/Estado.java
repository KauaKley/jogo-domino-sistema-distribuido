package br.edu.domino.aplicacao;

import br.edu.domino.dominio.Sala;
import java.util.HashMap;
import java.util.Map;

public final class Estado {
    Map<String, Sala> salas = new HashMap<>();
    long versao;

    public Sala sala(String codigo) {
        return salas.get(codigo);
    }
}
