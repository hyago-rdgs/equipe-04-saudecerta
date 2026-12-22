package br.edu.ifpa.saudecerta.auditoria.adaptador.config;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;

import br.edu.ifpa.saudecerta.auditoria.adaptador.remoto.TrilhaRemota;
import br.edu.ifpa.saudecerta.auditoria.aplicacao.TrilhaDeAuditoria;

/**
 * Ponto de montagem do destino remoto. So existe com {@code saudecerta.auditoria.destino=remoto};
 * nesse caso o bean {@link TrilhaDeAuditoria} injetado no despachante e na consulta passa a
 * ser a {@link TrilhaRemota} em vez da TrilhaLocal.
 *
 * Os timeouts sao curtos de proposito: e melhor falhar rapido e tentar de novo depois
 * (a caixa de saida guarda o evento) do que prender threads esperando um servico caido.
 */
@Configuration
@ConditionalOnProperty(name = "saudecerta.auditoria.destino", havingValue = "remoto")
@EnableConfigurationProperties(ServicoDeAuditoriaPropriedades.class)
public class ClienteDoServicoDeAuditoria {

    public static final String CABECALHO_DA_CHAVE = "X-Api-Key";

    @Bean
    public TrilhaDeAuditoria trilhaRemota(RestClient.Builder construtor, ServicoDeAuditoriaPropriedades servico) {
        if (!StringUtils.hasText(servico.chave())) {
            throw new IllegalStateException(
                    "Destino remoto sem saudecerta.auditoria.servico.chave: o serviço de auditoria recusaria as chamadas.");
        }
        SimpleClientHttpRequestFactory fabrica = new SimpleClientHttpRequestFactory();
        fabrica.setConnectTimeout(servico.timeoutConexao());
        fabrica.setReadTimeout(servico.timeoutLeitura());
        RestClient cliente = construtor.clone()
                .baseUrl(servico.url())
                .requestFactory(fabrica)
                .defaultHeader(CABECALHO_DA_CHAVE, servico.chave())
                .build();
        return new TrilhaRemota(cliente, servico.url());
    }
}
