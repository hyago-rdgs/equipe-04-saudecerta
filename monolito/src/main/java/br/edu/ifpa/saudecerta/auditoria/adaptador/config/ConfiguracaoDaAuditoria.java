package br.edu.ifpa.saudecerta.auditoria.adaptador.config;

import java.time.Duration;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import br.edu.ifpa.saudecerta.auditoria.dominio.PoliticaDeNovasTentativas;

/**
 * Monta, a partir da configuracao, os objetos do dominio que o Spring nao cria sozinho.
 * O dominio continua sem nenhuma anotacao: quem decide os valores e este ponto de montagem.
 */
@Configuration
public class ConfiguracaoDaAuditoria {

    @Bean
    public PoliticaDeNovasTentativas politicaDeNovasTentativas(
            @Value("${saudecerta.auditoria.despacho.espera-inicial:PT2S}") Duration esperaInicial,
            @Value("${saudecerta.auditoria.despacho.espera-maxima:PT5M}") Duration esperaMaxima) {
        return new PoliticaDeNovasTentativas(esperaInicial, esperaMaxima);
    }
}
