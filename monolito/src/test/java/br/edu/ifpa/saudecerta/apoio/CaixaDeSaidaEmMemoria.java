package br.edu.ifpa.saudecerta.apoio;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import br.edu.ifpa.saudecerta.auditoria.aplicacao.CaixaDeSaida;
import br.edu.ifpa.saudecerta.auditoria.dominio.EventoPendente;

/** Dublê da porta CaixaDeSaida: testa o despachante sem banco. */
public class CaixaDeSaidaEmMemoria implements CaixaDeSaida {

    private final Map<Long, EventoPendente> eventos = new LinkedHashMap<>();
    private long proximoId = 1;

    @Override
    public void guardar(EventoPendente e) {
        long id = proximoId++;
        eventos.put(id, new EventoPendente(id, e.eventoId(), e.ocorridoEm(), e.evento(), e.tentativas(),
                e.proximaTentativaEm(), e.ultimoErro()));
    }

    @Override
    public List<EventoPendente> prontosParaEntrega(LocalDateTime agora, int limite) {
        return eventos.values().stream().filter(e -> e.prontoParaEntregaEm(agora))
                .sorted(Comparator.comparing(EventoPendente::id)).limit(limite)
                .map(CaixaDeSaidaEmMemoria::copia).toList();
    }

    @Override
    public void reagendar(List<EventoPendente> lote) {
        lote.forEach(e -> eventos.put(e.id(), copia(e)));
    }

    @Override
    public void remover(List<EventoPendente> entregues) {
        entregues.forEach(e -> eventos.remove(e.id()));
    }

    @Override
    public long contarPendentes() {
        return eventos.size();
    }

    @Override
    public Optional<LocalDateTime> ocorrenciaMaisAntiga() {
        return eventos.values().stream().map(EventoPendente::ocorridoEm).min(Comparator.naturalOrder());
    }

    public List<EventoPendente> todos() {
        return new ArrayList<>(eventos.values());
    }

    private static EventoPendente copia(EventoPendente e) {
        return new EventoPendente(e.id(), e.eventoId(), e.ocorridoEm(), e.evento(), e.tentativas(),
                e.proximaTentativaEm(), e.ultimoErro());
    }
}
