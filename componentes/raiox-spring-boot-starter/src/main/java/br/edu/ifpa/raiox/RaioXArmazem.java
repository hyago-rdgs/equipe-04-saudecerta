package br.edu.ifpa.raiox;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ConcurrentLinkedDeque;

/**
 * Mantem em memoria os ultimos rastros (quantidade em {@code raiox.limite}).
 * Nao e persistido: e uma ferramenta de observacao para desenvolvimento e aula.
 */
public class RaioXArmazem {

    private final int limite;
    private final ConcurrentLinkedDeque<Rastro> rastros = new ConcurrentLinkedDeque<>();

    public RaioXArmazem(int limite) {
        if (limite < 1) {
            throw new IllegalArgumentException("raiox.limite precisa ser maior que zero.");
        }
        this.limite = limite;
    }

    void guardar(Rastro rastro) {
        rastros.addFirst(rastro);
        while (rastros.size() > limite) {
            rastros.pollLast();
        }
    }

    public Optional<Rastro> buscar(String id) {
        return rastros.stream().filter(r -> r.getId().equals(id)).findFirst();
    }

    public List<Rastro> recentes() {
        return new ArrayList<>(rastros);
    }
}
