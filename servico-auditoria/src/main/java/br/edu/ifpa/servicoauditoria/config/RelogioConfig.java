package br.edu.ifpa.servicoauditoria.config;

import java.time.Clock;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** O "agora" injetado, como no monolito: testes podem fixar o relogio. */
@Configuration(proxyBeanMethods = false)
public class RelogioConfig {

    @Bean
    public Clock relogio() {
        return Clock.systemDefaultZone();
    }
}
