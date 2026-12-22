package br.edu.ifpa.saudecerta.auditoria.aplicacao;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import br.edu.ifpa.saudecerta.auditoria.api.Auditoria;
import br.edu.ifpa.saudecerta.auditoria.api.EventoDeAuditoria;

/**
 * Auditoria SINCRONA - o comportamento da ADR 0003, mantido como alternativa
 * configuravel ({@code saudecerta.auditoria.entrega=sincrona}) para as medicoes
 * "antes e depois" do Projeto Final (docs/medicoes-raio-x.md).
 *
 * Cada operacao auditada espera a gravacao na trilha. Com o destino remoto, isso
 * significa uma chamada HTTP dentro da requisicao: se o servico de auditoria cair,
 * a operacao de negocio falha (503). E a opcao "falha rapida" discutida na ADR 0013.
 */
@Service
@ConditionalOnProperty(name = "saudecerta.auditoria.entrega", havingValue = "sincrona")
public class AuditoriaSincrona implements Auditoria {

    private final TrilhaDeAuditoria trilha;
    private final Clock relogio;

    public AuditoriaSincrona(TrilhaDeAuditoria trilha, Clock relogio) {
        this.trilha = trilha;
        this.relogio = relogio;
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void registrar(EventoDeAuditoria evento) {
        entregar(evento);
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void registrarNaTransacaoAtual(EventoDeAuditoria evento) {
        entregar(evento);
    }

    private void entregar(EventoDeAuditoria evento) {
        trilha.entregar(List.of(RegistroDaTrilha.de(UUID.randomUUID().toString(), LocalDateTime.now(relogio), evento)));
    }
}
