package br.edu.ifpa.saudecerta.auditoria.adaptador.config;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Como encontrar o servico de auditoria ({@code saudecerta.auditoria.servico.*}).
 *
 * @param url             endereco base, ex.: http://localhost:8081
 * @param chave           segredo compartilhado enviado no cabecalho X-Api-Key
 * @param timeoutConexao  quanto esperar para abrir a conexao (servico fora do ar)
 * @param timeoutLeitura  quanto esperar pela resposta (servico lento)
 */
@ConfigurationProperties(prefix = "saudecerta.auditoria.servico")
public record ServicoDeAuditoriaPropriedades(
        @DefaultValue("http://localhost:8081") String url,
        String chave,
        @DefaultValue("500ms") Duration timeoutConexao,
        @DefaultValue("2s") Duration timeoutLeitura) {
}
