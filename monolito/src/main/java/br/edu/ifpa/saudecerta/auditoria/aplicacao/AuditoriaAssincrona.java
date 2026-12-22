package br.edu.ifpa.saudecerta.auditoria.aplicacao;

import java.time.Clock;
import java.time.LocalDateTime;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import br.edu.ifpa.saudecerta.auditoria.api.Auditoria;
import br.edu.ifpa.saudecerta.auditoria.api.EventoDeAuditoria;
import br.edu.ifpa.saudecerta.auditoria.dominio.EventoPendente;

/**
 * Auditoria ASSINCRONA com caixa de saida transacional (PF-2, ADR 0012). E o padrao.
 *
 * No caminho da requisicao, so um INSERT pequeno na caixa de saida, no banco do
 * proprio monolito. A entrega a trilha (local ou no servico de auditoria) acontece
 * depois, em outra thread, pelo {@link DespachanteDaAuditoria}.
 *
 * E se o processo cair entre a operacao e a entrega? O evento ja esta gravado na
 * caixa de saida e sera entregue quando a aplicacao voltar. E se cair ANTES do
 * commit? Entao a operacao tambem nao aconteceu (no caso de registrarNaTransacaoAtual).
 *
 * As duas variantes mantem a semantica da ADR 0003:
 * - registrar: transacao propria (REQUIRES_NEW) - a tentativa fica registrada mesmo
 *   que a operacao de negocio sofra rollback;
 * - registrarNaTransacaoAtual: na transacao da operacao (MANDATORY) - tudo ou nada.
 */
@Service
@ConditionalOnProperty(name = "saudecerta.auditoria.entrega", havingValue = "assincrona", matchIfMissing = true)
public class AuditoriaAssincrona implements Auditoria {

    private final CaixaDeSaida caixa;
    private final ApplicationEventPublisher publicador;
    private final Clock relogio;

    public AuditoriaAssincrona(CaixaDeSaida caixa, ApplicationEventPublisher publicador, Clock relogio) {
        this.caixa = caixa;
        this.publicador = publicador;
        this.relogio = relogio;
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void registrar(EventoDeAuditoria evento) {
        enfileirar(evento);
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void registrarNaTransacaoAtual(EventoDeAuditoria evento) {
        enfileirar(evento);
    }

    private void enfileirar(EventoDeAuditoria evento) {
        caixa.guardar(EventoPendente.novo(evento, LocalDateTime.now(relogio)));
        // Aviso para o despacho automatico: so e entregue DEPOIS do commit (ver DisparoAutomaticoDaAuditoria).
        publicador.publishEvent(new EventoEnfileirado());
    }

    /** Sinal interno: ha evento novo na caixa de saida. Nao carrega dados - a caixa e a fonte da verdade. */
    public record EventoEnfileirado() {
    }
}
