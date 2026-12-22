package br.edu.ifpa.saudecerta.compartilhado.erro;

/**
 * Uma dependencia externa (outro servico) nao respondeu a tempo.
 * Vira 503 Service Unavailable: o problema nao e do cliente, e pode passar.
 */
public class ServicoIndisponivelException extends RuntimeException {

    public ServicoIndisponivelException(String mensagem, Throwable causa) {
        super(mensagem, causa);
    }
}
