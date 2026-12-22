package br.edu.ifpa.saudecerta.auditoria.aplicacao;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import br.edu.ifpa.saudecerta.auditoria.dominio.EventoPendente;

/**
 * Porta de saida: a caixa de saida (outbox) dos eventos de auditoria.
 *
 * Fica no MESMO banco das operacoes de negocio. E isso que garante que, se a
 * operacao foi gravada, o evento tambem foi: os dois entram (ou saem) juntos.
 */
public interface CaixaDeSaida {

    void guardar(EventoPendente evento);

    /** Os mais antigos cuja proxima tentativa ja venceu, em ordem de chegada. */
    List<EventoPendente> prontosParaEntrega(LocalDateTime agora, int limite);

    void reagendar(List<EventoPendente> eventos);

    void remover(List<EventoPendente> entregues);

    long contarPendentes();

    Optional<LocalDateTime> ocorrenciaMaisAntiga();
}
