package br.edu.ifpa.saudecerta.auditoria.aplicacao;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import br.edu.ifpa.saudecerta.auditoria.aplicacao.AuditoriaAssincrona.EventoEnfileirado;
import jakarta.annotation.PreDestroy;

/**
 * Quando o despachante roda. Dois gatilhos, uma unica thread de entrega:
 *
 * 1. logo depois do COMMIT de uma transacao que enfileirou evento - baixa latencia
 *    (o registro costuma aparecer na trilha em milissegundos);
 * 2. varredura periodica - reentrega o que falhou e o que ficou para tras se o
 *    processo caiu antes de despachar.
 *
 * Pedidos que chegam enquanto ja ha um despacho na fila sao agrupados num so.
 * Desligavel com {@code saudecerta.auditoria.despacho.automatico=false} (os testes
 * de integracao fazem isso para controlar o momento da entrega).
 */
@Component
@EnableScheduling
@ConditionalOnProperty(name = "saudecerta.auditoria.despacho.automatico", havingValue = "true", matchIfMissing = true)
public class DisparoAutomaticoDaAuditoria {

    private static final Logger LOG = LoggerFactory.getLogger(DisparoAutomaticoDaAuditoria.class);

    private final DespachanteDaAuditoria despachante;
    private final ExecutorService entregador = Executors.newSingleThreadExecutor(tarefa -> {
        Thread thread = new Thread(tarefa, "auditoria-entrega");
        thread.setDaemon(true);
        return thread;
    });
    private final AtomicBoolean pedidoNaFila = new AtomicBoolean();

    public DisparoAutomaticoDaAuditoria(DespachanteDaAuditoria despachante) {
        this.despachante = despachante;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void aoEnfileirar(EventoEnfileirado sinal) {
        solicitar();
    }

    @Scheduled(fixedDelayString = "${saudecerta.auditoria.despacho.varredura-ms:5000}",
            initialDelayString = "${saudecerta.auditoria.despacho.varredura-ms:5000}")
    public void varrer() {
        solicitar();
    }

    void solicitar() {
        if (pedidoNaFila.compareAndSet(false, true)) {
            entregador.execute(() -> {
                pedidoNaFila.set(false);
                try {
                    despachante.despacharPendentes();
                } catch (RuntimeException erro) {
                    // Ex.: banco do monolito indisponivel. A proxima varredura tenta de novo.
                    LOG.error("Auditoria: falha inesperada no despacho", erro);
                }
            });
        }
    }

    @PreDestroy
    void parar() {
        entregador.shutdown();
    }
}
