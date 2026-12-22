package br.edu.ifpa.saudecerta.auditoria.aplicacao;

import java.util.List;

/**
 * Porta de saida: onde a trilha de auditoria efetivamente mora.
 *
 * Dois adaptadores, escolhidos por configuracao ({@code saudecerta.auditoria.destino}):
 * - {@code local}: tabela no banco do proprio monolito (como antes do Projeto Final);
 * - {@code remoto}: o servico de auditoria, via HTTP (PF-1, ADR 0013).
 *
 * Quem usa esta porta nao sabe qual dos dois esta ligado: isso e a injecao de
 * dependencias fazendo o seu trabalho.
 */
public interface TrilhaDeAuditoria {

    /**
     * Grava os registros. Deve ser idempotente pelo eventoId: o mesmo evento pode
     * chegar mais de uma vez (entrega "pelo menos uma vez").
     *
     * @throws TrilhaIndisponivelException se o destino nao puder receber agora
     */
    void entregar(List<RegistroDaTrilha> registros);

    /** Ultimos 200 registros; com pacienteId, apenas os que tocam aquele paciente. */
    List<RegistroDaTrilha> consultar(Long pacienteId);

    /** Texto para humanos: onde a trilha esta. Aparece na tela de auditoria. */
    String descricao();
}
