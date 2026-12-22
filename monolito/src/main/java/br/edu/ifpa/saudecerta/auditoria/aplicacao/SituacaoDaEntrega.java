package br.edu.ifpa.saudecerta.auditoria.aplicacao;

import java.time.LocalDateTime;

/**
 * Painel de observacao da entrega assincrona: o que esta parado na caixa de saida
 * e ha quanto tempo. E o que o operador olha quando o servico de auditoria cai.
 *
 * @param pendentes            eventos ainda nao entregues a trilha
 * @param pendenteMaisAntigo   instante da operacao mais antiga ainda sem registro na trilha
 * @param entreguesDesdeInicio contador desde que este processo subiu
 */
public record SituacaoDaEntrega(String entrega, String destino, long pendentes, LocalDateTime pendenteMaisAntigo,
        long entreguesDesdeInicio, LocalDateTime ultimaEntregaEm, LocalDateTime ultimaFalhaEm, String ultimaFalha) {
}
