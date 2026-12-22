package br.edu.ifpa.saudecerta.auditoria.aplicacao;

import br.edu.ifpa.saudecerta.compartilhado.erro.ServicoIndisponivelException;

/** O destino da trilha nao respondeu (fora do ar, lento demais ou recusou a chamada). */
public class TrilhaIndisponivelException extends ServicoIndisponivelException {

    public TrilhaIndisponivelException(String mensagem, Throwable causa) {
        super(mensagem, causa);
    }
}
